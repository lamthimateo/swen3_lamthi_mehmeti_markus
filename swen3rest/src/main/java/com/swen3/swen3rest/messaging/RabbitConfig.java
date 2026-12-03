package com.swen3.swen3rest.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    @Bean
    public Queue ocrQueue(@Value("${app.rabbitmq.ocr-queue}") String name) {
        return new Queue(name, true);
    }

    @Bean
    public JacksonJsonMessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }

        @Bean
    public FanoutExchange ocrCompletedExchange(@Value("${app.rabbitmq.ocr-completed-exchange}") String name) {
        return new FanoutExchange(name, true, false);
    }

    /** swen3rest's own copy of every OCR result, used to store the text in the database. */
    @Bean
    public Queue ocrResultQueue(@Value("${app.rabbitmq.ocr-result-queue}") String name) {
        return new Queue(name, true);
    }

    @Bean
    public Binding ocrResultBinding(@Qualifier("ocrResultQueue") Queue ocrResultQueue, FanoutExchange ocrCompletedExchange) {
        return BindingBuilder.bind(ocrResultQueue).to(ocrCompletedExchange);
    }

    @Bean
    public Queue summaryQueue(@Value("${app.rabbitmq.summary-queue}") String name) {
        return new Queue(name, true);
    }
}