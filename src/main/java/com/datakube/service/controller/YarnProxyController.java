package com.datakube.service.controller;

import com.datakube.service.service.YarnProxyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/yarn")
public class YarnProxyController {
    private static final Logger logger = LoggerFactory.getLogger(YarnProxyController.class);
    @Autowired
    private YarnProxyService sparkProxyService;

    @GetMapping("/{applicationId}/**")
    public ResponseEntity<byte[]> proxyGet(
            @PathVariable("applicationId") String applicationId,
            HttpServletRequest request) {
        return sparkProxyService.proxyGet(applicationId, request);
    }

    @GetMapping("/")
    public String test() {
        return "Service is running fine!!!";
    }
}
