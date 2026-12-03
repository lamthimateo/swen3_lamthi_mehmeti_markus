package com.swen3.ocr_worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Publishes the OCR result to the ocr-completed exchange. */
@Component
public class IndexJobPublisher {

    private static final Logger log = LoggerFactory.getLogger(IndexJobPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchangeName;

    public IndexJobPublisher(RabbitTemplate rabbitTemplate,
                             @Value("${app.rabbitmq.ocr-completed-exchange}") String exchangeName) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchangeName = exchangeName;
    }

    public void publish(IndexJobMessage message) {
        // fanout exchange: the routing key is ignored, every bound queue gets a copy
        rabbitTemplate.convertAndSend(exchangeName, "", message);
        log.info("Published OCR result for document {} to exchange '{}'", message.documentId(), exchangeName);
    }
}
