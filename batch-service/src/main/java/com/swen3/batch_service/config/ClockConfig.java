package com.swen3.batch_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** One place for "now", so tests can pass a fixed clock instead. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
