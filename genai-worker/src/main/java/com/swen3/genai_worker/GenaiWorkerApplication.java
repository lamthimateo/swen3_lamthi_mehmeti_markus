package com.swen3.genai_worker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan   // picks up GeminiProperties
public class GenaiWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(GenaiWorkerApplication.class, args);
    }
}