package com.datakube.service.controller;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/test")
public class TestController {

    @GetMapping("/")
    public String testServer() {
        return "server Running successfully!!!";
    }
}
