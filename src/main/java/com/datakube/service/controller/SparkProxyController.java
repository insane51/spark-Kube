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
@RequestMapping("/spark")
public class SparkProxyController {

    @Autowired
    private SparkProxyService sparkProxyService;

    private final RestTemplate restTemplate = new RestTemplate();

    private static final String SPARK_UI_PORT = "4040";

    private static final Logger logger = LoggerFactory.getLogger(SparkProxyController.class);

    @GetMapping("/{applicationId}/**")
    public ResponseEntity<byte[]> proxyGet(
            @PathVariable("applicationId") String applicationId,
            HttpServletRequest request) {
        return sparkProxyService.proxyGet(applicationId,request);
    }


    // Helper method to log headers
    private String getHeadersAsString(HttpServletRequest request) {
        StringBuilder headers = new StringBuilder();
        Collections.list(request.getHeaderNames()).forEach(headerName -> {
            headers.append(headerName).append(": ").append(request.getHeader(headerName)).append("; ");
        });
        return headers.toString();
    }


    @GetMapping("/proxy/**")
    public ResponseEntity<byte[]> proxySparkStatic(HttpServletRequest request) {
        System.out.println("=== [Proxy Static Request  1] ===");

        // 1️⃣ Get Referer header
        String referer = request.getHeader("Referer");
        System.out.println("Referer: " + referer);

        if (referer == null || !referer.contains("/spark/")) {
            return ResponseEntity.badRequest().body("Missing or invalid Referer header".getBytes());
        }

        // 2️⃣ Extract Pod IP from Referer
        String podIp;
        try {
            String[] parts = referer.split("/spark/");
            podIp = parts[1].split("/")[0];
            System.out.println("Extracted Pod IP: " + podIp);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Unable to extract Pod IP".getBytes());
        }

        // 3️⃣ Build target URL using Pod IP + request path
        String requestUri = request.getRequestURI();
        // Example: /proxy/spark-459e984dc9f842539e24cdbe790ca953/static/bootstrap.min.css
        String path = requestUri.replaceFirst("^/proxy", "");
        String targetUrl = "http://" + podIp + ":4040" + path;

        if (request.getQueryString() != null) {
            targetUrl += "?" + request.getQueryString();
        }
        System.out.println("Forwarding to target: " + targetUrl);

        // 4️⃣ Forward headers
        HttpHeaders headers = new HttpHeaders();
        Collections.list(request.getHeaderNames()).forEach(h -> {
            headers.add(h, request.getHeader(h));
            System.out.println("Header: " + h + " = " + request.getHeader(h));
        });

        HttpEntity<Void> entity = new HttpEntity<>(headers);

        // 5️⃣ Proxy the request
        try {
            ResponseEntity<byte[]> response =
                    restTemplate.exchange(targetUrl, HttpMethod.GET, entity, byte[].class);
            System.out.println("Response status: " + response.getStatusCode());
            return ResponseEntity.status(response.getStatusCode())
                    .headers(response.getHeaders())
                    .body(response.getBody());
        } catch (Exception e) {
            System.out.println("Proxy error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(("Proxy error: " + e.getMessage()).getBytes());
        }
    }


    @GetMapping("/")
    public String test(){
        return "Service is running fine!!!";
    }
}
