package com.datakube.service.controller;


import com.datakube.service.util.Util;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.annotation.RequestScope;

@RestController
@RequestMapping("/test")
public class TestController {

    @GetMapping("/")
    public String testServer(){
        return "server Running successfully!!!";
    }
}
