package com.datakube.service.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SparkApplicationRequest {

    @JsonProperty("appName")
    private String appName;

    @JsonProperty("mainClass")
    private String mainClass;

    @JsonProperty("image")
    private String image;

    @JsonProperty("arguments")
    private List<String> arguments;

    @JsonProperty("mainJarPath")
    private String mainJarPath;

    @JsonProperty("namespace")
    private String namespace = "default";

    @JsonProperty("driverCores")
    private int driverCores = 1;

    @JsonProperty("driverMemory")
    private String driverMemory = "512m";

    @JsonProperty("executorCores")
    private int executorCores = 1;

    @JsonProperty("executorMemory")
    private String executorMemory = "512m";

    @JsonProperty("executorInstances")
    private int executorInstances = 2;

    // Optional user-defined sparkConf overrides
    @JsonProperty("sparkConf")
    private Map<String, String> sparkConf;
}

