package com.datakube.service.controller;

import feign.Feign;
import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.models.V1PodList;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.cloud.openfeign.support.SpringDecoder;
import org.springframework.cloud.openfeign.support.SpringEncoder;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.ObjectFactory;
import io.kubernetes.client.openapi.models.V1Pod;
import io.kubernetes.client.openapi.models.V1PodList;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/spark-ui")
public class SparkUiProxyController {

    @Autowired
    private CoreV1Api coreV1Api;

    @GetMapping("/")
    public String test(){
        return "hello Service in running fine!!!";
    }

    private RestTemplate restTemplate = new RestTemplate();

    @GetMapping("/{appName}/**")
    public ResponseEntity<byte[]> proxyGet(@PathVariable String appName, HttpServletRequest request) throws Exception {
        System.out.println("get application api called!!!");
        String driverIp = getDriverPodIp(appName);
        if (driverIp == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(("No running Spark driver pod for " + appName).getBytes());
        }

        // Construct path to forward
        String path = request.getRequestURI().replace("/spark-ui/" + appName, "");
        String url = "http://" + driverIp + ":4040" + path;

        System.out.println("path ::" + path);
        System.out.println("url ::" + url);

        // Forward GET request
        ResponseEntity<byte[]> response = restTemplate.exchange(
                URI.create(url),
                HttpMethod.GET,
                null,
                byte[].class
        );
        return buildResponse(response);
    }

    private ResponseEntity<byte[]> buildResponse(ResponseEntity<byte[]> response) {
        HttpHeaders headers = new HttpHeaders();
        response.getHeaders().forEach((k, v) -> headers.put(k, v));
        return new ResponseEntity<>(response.getBody(), headers, response.getStatusCode());
    }



//    @PostMapping("/{appName}/**")
//    public ResponseEntity<byte[]> proxyPost(@PathVariable String appName, @RequestBody byte[] body, HttpServletRequest request) throws Exception {
//        String driverIp = getDriverPodIp(appName);
//        if (driverIp == null) {
//            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(("No running Spark driver pod for " + appName).getBytes());
//        }
//
//        String path = request.getRequestURI().replace("/spark-ui/" + appName + "/", "");
//        return sparkUiClient.forwardPost(path, body);
//    }

    private String getDriverPodIp(String appName) throws ApiException {
        V1PodList pods = coreV1Api.listNamespacedPod(
                "default", null, null, null, null,
                "spark-app-name=" + appName + ",spark-role=driver", null, null, null, null, null
        );
        if (pods.getItems().isEmpty()) return null;
        return pods.getItems().get(0).getStatus().getPodIP();
    }


    @GetMapping("/ls")
    public String printAllNodes() throws ApiException {

        String labelSelector = "spark-role=driver"; // only driver pods
        String fieldSelector = "status.phase=Running"; // only running pods

        V1PodList podList = coreV1Api.listNamespacedPod(
                "default",       // namespace
                null, null, null, null, // pretty, allowWatchBookmarks, _continue, fieldSelector
                labelSelector,   // label selector
                null, null, null, null, null // limit, resourceVersion, timeoutSeconds, watch, options
        );

// filter again if needed (optional)
        List<V1Pod> runningDriverPods = podList.getItems().stream()
                .filter(p -> "Running".equals(p.getStatus().getPhase()))
                .collect(Collectors.toList());

        for (V1Pod pod : runningDriverPods) {
            String podName = pod.getMetadata().getName();
            String phase = pod.getStatus().getPhase(); // Pending, Running, Succeeded, Failed
            String hostIP = pod.getStatus().getHostIP();
            String podIP = pod.getStatus().getPodIP();

            System.out.println("Pod: " + podName);
            System.out.println("  Namespace: " + pod.getMetadata().getNamespace());
            System.out.println("  Phase: " + phase);
            System.out.println("  Node: " + hostIP);
            System.out.println("  PodIP: " + podIP);

            if (pod.getSpec() != null && pod.getSpec().getContainers() != null) {
                pod.getSpec().getContainers().forEach(container -> {
                    System.out.println("    Container: " + container.getName());
                    System.out.println("      Image: " + container.getImage());
                    System.out.println("      Ports: " + container.getPorts());
                });
            }

            if (pod.getStatus() != null && pod.getStatus().getContainerStatuses() != null) {
                pod.getStatus().getContainerStatuses().forEach(status -> {
                    System.out.println("    ContainerStatus: " + status.getName());
                    System.out.println("      Ready: " + status.getState());
                    System.out.println("      Started: " + status.getStarted());
                    System.out.println("      RestartCount: " + status.getRestartCount());
                    if (status.getState() != null) {
                        System.out.println("      State: " + status.getState().toString());
                    }
                });
            }
            System.out.println("--------------------------------------------------");
        }

        return "success";


    }
}

