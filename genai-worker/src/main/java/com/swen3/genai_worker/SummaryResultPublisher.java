package com.swen3.genai_worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SummaryResultPublisher {

    private static final Logger log = LoggerFactory.getLogger(SummaryResultPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String queueName;

    public SummaryResultPublisher(RabbitTemplate rabbitTemplate, @Value("${app.rabbitmq.summary-queue}") String queueName) {
        this.rabbitTemplate = rabbitTemplate;
        this.queueName = queueName;
    }

    public void publish(SummaryResultMessage message) {
        rabbitTemplate.convertAndSend(queueName, message);
        log.info("Published summary result for document {} (success={})", message.documentId(), message.success());
    }
}