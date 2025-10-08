package com.datakube.service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.apis.CustomObjectsApi;
import io.kubernetes.client.openapi.models.V1DeleteOptions;
import io.kubernetes.client.openapi.models.V1Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class SparkSubmitService {
    @Autowired
    private CustomObjectsApi customObjectsApi;

    @Autowired
    private CoreV1Api coreV1Api;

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
    public List<String> deployK8sObjects(List<Map<String, Object>> k8sObjects,String namespace) throws ApiException {
        namespace = SparkSubmitService.NAMESPACE;
        List<String> deployed = new ArrayList<>();

        for (Map<String, Object> obj : k8sObjects) {
            String kind = (String) obj.get("kind");
            String apiVersion = (String) obj.get("apiVersion");

            if ("SparkApplication".equals(kind) && "sparkoperator.k8s.io/v1beta2".equals(apiVersion)) {
                deployed.add(addSparkApplication(obj));
            } else if ("Service".equals(kind) && apiVersion.startsWith("v1")) {
                deployed.add(addService(obj));
            } else {
                throw new IllegalArgumentException("Unsupported kind/apiVersion: " + kind + "/" + apiVersion);
            }
        }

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
