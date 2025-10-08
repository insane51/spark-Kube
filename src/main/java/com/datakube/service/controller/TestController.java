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


    @PostMapping("/html")
    public String testUrlRewritter(){
        return Util.rewriteInternalUrls(Util.SPARK_UI_JOBS_PAGE,"/gateway/default/spark/application_000001");
    }
}
