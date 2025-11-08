package com.datakube.service.controller;

import com.datakube.service.model.SparkApplicationRequest;
import com.datakube.service.service.SparkSubmitService;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.util.Yaml;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/spark")
public class SparkController {
    private static final Logger logger = LoggerFactory.getLogger(SparkController.class);
    @Autowired
    private SparkSubmitService sparkSubmitService;


    @PostMapping("/submit")
    public ResponseEntity<?> submitSparkJob(@RequestBody SparkApplicationRequest sparkApplicationRequest,
                                            @RequestParam(defaultValue = "default") String namespace) {
        logger.info("Received Spark job submission for app: {}", sparkApplicationRequest.getAppName());
        logger.info("body : {}",sparkApplicationRequest);
        try {
            Object result = sparkSubmitService.deployK8sObjects(sparkApplicationRequest, namespace);
            return ResponseEntity.ok(result);
        } catch (ApiException e) {
            return ResponseEntity.status(e.getCode()).body(e.getResponseBody());
        }
    }

    @PostMapping("/kill")
    public ResponseEntity<?> killSparkSubmit(@RequestParam String name,
                                            @RequestParam(defaultValue = "default") String namespace) {
        logger.info("===========request receive===========");
        logger.info("kill application : {}",name);
        try {
            sparkSubmitService.killSparkApplication(name);
            return ResponseEntity.ok("sucess");
        } catch (ApiException e) {
            return ResponseEntity.status(e.getCode()).body(e.getResponseBody());
        }
    }


}
