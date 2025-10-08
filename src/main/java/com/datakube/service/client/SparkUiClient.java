//package com.datakube.service.client;
//
//import org.springframework.cloud.openfeign.FeignClient;
//import org.springframework.http.ResponseEntity;
//import org.springframework.stereotype.Component;
//import org.springframework.web.bind.annotation.*;
//
//@Component
//@FeignClient(name = "spark-ui-client", url = "http://localhost")
//public interface SparkUiClient {
//
//    @GetMapping("/{path:**}")
//    ResponseEntity<byte[]> forwardGet(@PathVariable("path") String path);
//
//    @PostMapping("/{path:**}")
//    ResponseEntity<byte[]> forwardPost(@PathVariable("path") String path, @RequestBody byte[] body);
//}