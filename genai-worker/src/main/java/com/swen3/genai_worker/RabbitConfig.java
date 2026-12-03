package com.swen3.genai_worker;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Declarations are idempotent, so it does not matter whether this service or ocr-worker starts first. */
@Configuration
public class RabbitConfig {

    @Bean
    public FanoutExchange ocrCompletedExchange(@Value("${app.rabbitmq.ocr-completed-exchange}") String name) {
        return new FanoutExchange(name, true, false);
    }

    @Bean
    public Queue genaiQueue(@Value("${app.rabbitmq.genai-queue}") String name) {
        return new Queue(name, true);
    }

    @Bean
    public Binding genaiBinding(@Qualifier("genaiQueue") Queue genaiQueue, FanoutExchange ocrCompletedExchange) {
        return BindingBuilder.bind(genaiQueue).to(ocrCompletedExchange);
    }

    @Bean
    public Queue summaryQueue(@Value("${app.rabbitmq.summary-queue}") String name) {
        return new Queue(name, true);
    }

    @Bean
    public JacksonJsonMessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }
}