package com.datakube.service.service;

import com.datakube.service.builder.SparkYamlBuilder;
import com.datakube.service.entity.SparkApplication;
import com.datakube.service.model.SparkApplicationRequest;
import com.datakube.service.repository.SparkApplicationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.apis.CustomObjectsApi;
import io.kubernetes.client.openapi.models.V1DeleteOptions;
import io.kubernetes.client.openapi.models.V1Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class SparkSubmitService {

    private static Logger logger = LoggerFactory.getLogger(SparkSubmitService.class);
    @Autowired
    private CustomObjectsApi customObjectsApi;
    @Autowired
    private CoreV1Api coreV1Api;
    @Autowired
    private SparkYamlBuilder sparkYamlBuilder;

    @Autowired
    private SparkApplicationRepository sparkApplicationRepository;

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String NAMESPACE = "default";
    private static final String GROUP = "sparkoperator.k8s.io";
    private static final String VERSION = "v1beta2";
    private static final String PLURAL = "sparkapplications";

    /**
     * Submits a SparkApplication CRD to Kubernetes dynamically
     * @param sparkAppSpec The SparkApplication spec as Map
     * @param namespace Kubernetes namespace
     * @return Object representing the created CRD
     * @throws ApiException if Kubernetes API fails
     */
    /**
     * Main orchestrator to deploy any Kubernetes objects
     */

    public String submitNewApplication(SparkApplicationRequest sparkApplicationRequest, String namespace){
        SparkApplication sparkApplication = SparkApplicationRequest.fromRequest(sparkApplicationRequest);
        return null;


    }

    public List<String> deployK8sObjects(SparkApplicationRequest sparkApplicationRequest, String namespace) throws ApiException {
        namespace = SparkSubmitService.NAMESPACE;
        List<String> deployed = new ArrayList<>();

        Map<String, Object> sparkAppYaml = sparkYamlBuilder.buildSparkDeployment(sparkApplicationRequest);

        deployed.add(addSparkApplication((Map<String, Object>)sparkAppYaml.get("sparkApplication")));
        deployed.add(addService((Map<String, Object>)sparkAppYaml.get("driverService")));

        return deployed;
    }


    /**
     * Deploy a SparkApplication CRD
     */
    public String addSparkApplication(Map<String, Object> sparkApp) throws ApiException {
        Object result = customObjectsApi.createNamespacedCustomObject(
                SparkSubmitService.GROUP,     // group
                SparkSubmitService.VERSION,                // version
                SparkSubmitService.NAMESPACE,                  // namespace
                SparkSubmitService.PLURAL,        // plural
                sparkApp,                   // body
                null, null, null
        );

        logger.info("result1 : {}", result);



        return "SparkApplication: " + ((Map<?,?>)sparkApp.get("metadata")).get("name");
    }

    /**
     * Deploy a core Kubernetes Service
     */
    public String addService(Map<String, Object> serviceObj) throws ApiException {
        V1Service service = mapper.convertValue(serviceObj, V1Service.class);
        coreV1Api.createNamespacedService(SparkSubmitService.NAMESPACE, service, null, null, null,null);
        return "Service: " + service.getMetadata().getName();
    }


    /**
     * Kill SparkApplication and remove driver service
     */
    public void killSparkApplication(String appName) throws ApiException {
        // Delete SparkApplication CRD
        deleteSparkApplication(appName);

        // Delete associated driver service
        String driverServiceName = appName + "-driver";
        deleteDriverService(driverServiceName);
    }


    /**
     * Delete SparkApplication CRD
     */
    public Object deleteSparkApplication(String appName) throws ApiException {
        V1DeleteOptions deleteOptions = new V1DeleteOptions();
        // optional: set gracePeriodSeconds if needed
        deleteOptions.setGracePeriodSeconds(0L);

        return customObjectsApi.deleteNamespacedCustomObject(
                GROUP,
                VERSION,
                NAMESPACE,
                PLURAL,
                appName,
                0,          // gracePeriodSeconds (deprecated)
                null,       // orphanDependents (deprecated)
                null,       // propagationPolicy
                null,       // dryRun
                deleteOptions
        );
    }

    /**
     * Delete the Spark driver service
     */
    public V1Service deleteDriverService(String serviceName) throws ApiException {
        V1DeleteOptions deleteOptions = new V1DeleteOptions();
        deleteOptions.setGracePeriodSeconds(0L);

        return coreV1Api.deleteNamespacedService(
                serviceName,
                NAMESPACE,
                null,       // pretty
                null,       // dryRun
                0,          // gracePeriodSeconds (deprecated)
                null,       // orphanDependents (deprecated)
                null,       // propagationPolicy
                deleteOptions
        );
    }
}
