package com.datakube.service.builder;

import com.datakube.service.model.SparkApplicationRequest;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class SparkYamlBuilder {

    private static final Map<String, String> DEFAULT_SPARK_CONF = Map.of(
            "spark.eventLog.enabled", "true",
            "spark.eventLog.dir", "file:/mnt/spark-events",
            "spark.history.fs.logDirectory", "file:/mnt/spark-events",
            "spark.history.fs.cleaner.enabled", "true",
            "spark.executor.logs.rolling.strategy", "time",
            "spark.executor.logs.rolling.time.interval", "daily",
            "spark.executor.logs.rolling.maxRetainedFiles", "10",
            "spark.kubernetes.driver.podRetentionPolicy", "Never",
            "spark.ui.enabled", "true",
            "spark.ui.port", "4040"
    );

    public Map<String, Object> buildSparkDeployment(SparkApplicationRequest request) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sparkApplication", buildSparkApplication(request));
        result.put("driverService", buildDriverService(request.getAppName()));
        return result;
    }

    private Map<String, Object> buildSparkApplication(SparkApplicationRequest request) {
        Map<String, Object> sparkApp = new LinkedHashMap<>();
        sparkApp.put("apiVersion", "sparkoperator.k8s.io/v1beta2");
        sparkApp.put("kind", "SparkApplication");

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("name", request.getAppName());
        metadata.put("namespace", request.getNamespace() != null ? request.getNamespace() : "default");
        sparkApp.put("metadata", metadata);

        Map<String, Object> spec = new HashMap<>();
        spec.put("type", "Scala");
        spec.put("mode", "cluster");
        spec.put("image", request.getImage());
        spec.put("imagePullPolicy", "IfNotPresent");
        spec.put("mainClass", request.getMainClass());
        spec.put("mainApplicationFile", request.getMainJarPath());
        spec.put("arguments", request.getArguments());

        // Driver spec
        Map<String, Object> driver = new HashMap<>();
        driver.put("cores", request.getDriverCores());
        driver.put("memory", request.getDriverMemory());
        driver.put("serviceAccount", "spark");
        driver.put("labels", Map.of("version", "3.5.5"));
        driver.put("volumeMounts", getStaticVolumeMounts());

        // Executor spec
        Map<String, Object> executor = new HashMap<>();
        executor.put("cores", request.getExecutorCores());
        executor.put("memory", request.getExecutorMemory());
        executor.put("instances", request.getExecutorInstances());
        executor.put("labels", Map.of("version", "3.5.5"));
        executor.put("volumeMounts", getStaticVolumeMounts());

        spec.put("driver", driver);
        spec.put("executor", executor);

        // Restart policy
        spec.put("restartPolicy", Map.of(
                "type", "OnFailure",
                "onFailureRetries", 2,
                "onFailureRetryInterval", 10,
                "onSubmissionFailureRetries", 3,
                "onSubmissionFailureRetryInterval", 20
        ));

        // Merge default + user sparkConf
        Map<String, String> mergedConf = new HashMap<>(DEFAULT_SPARK_CONF);
        if (request.getSparkConf() != null) {
            mergedConf.putAll(request.getSparkConf()); // user overrides defaults
        }
        spec.put("sparkConf", mergedConf);

        // Volumes
        spec.put("volumes", getStaticVolumes());

        sparkApp.put("spec", spec);
        return sparkApp;
    }

    private Map<String, Object> buildDriverService(String appName) {
        Map<String, Object> service = new LinkedHashMap<>();
        service.put("apiVersion", "v1");
        service.put("kind", "Service");

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("name", appName + "-driver");
        service.put("metadata", metadata);

        Map<String, Object> spec = new HashMap<>();
        spec.put("type", "ClusterIP");
        spec.put("selector", Map.of(
                "sparkoperator.k8s.io/app-name", appName,
                "sparkoperator.k8s.io/role", "driver"
        ));
        spec.put("ports", List.of(Map.of("protocol", "TCP", "port", 4040, "targetPort", 4040)));
        service.put("spec", spec);

        return service;
    }

    private List<Map<String, Object>> getStaticVolumeMounts() {
        return List.of(
                Map.of("name", "eventlog", "mountPath", "/mnt/spark-events"),
                Map.of("name", "spark-jobs", "mountPath", "/mnt/spark-jobs")
        );
    }

    private List<Map<String, Object>> getStaticVolumes() {
        return List.of(
                Map.of("name", "eventlog", "persistentVolumeClaim", Map.of("claimName", "spark-event-logs")),
                Map.of("name", "spark-jobs", "persistentVolumeClaim", Map.of("claimName", "spark-jobs-pvc"))
        );
    }
}
