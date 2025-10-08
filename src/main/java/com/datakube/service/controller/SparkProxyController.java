package com.datakube.service.controller;

import com.datakube.service.service.SparkProxyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Collections;

@RestController
@RequestMapping("/yarn")
public class SparkProxyController {
    private static final Logger logger = LoggerFactory.getLogger(SparkProxyController.class);
    @Autowired
    private SparkProxyService sparkProxyService;

    @GetMapping("/{applicationId}/**")
    public ResponseEntity<byte[]> proxyGet(
            @PathVariable("applicationId") String applicationId,
            HttpServletRequest request) {
        return sparkProxyService.proxyGet(applicationId,request);
    }

    @GetMapping("/")
    public String test(){
        return "Service is running fine!!!";
    }
}
