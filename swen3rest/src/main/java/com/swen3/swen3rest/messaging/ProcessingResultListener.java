package com.swen3.swen3rest.messaging;

import com.swen3.swen3rest.service.DocumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Receives the results of the workers and hands them to the service layer (the only place that writes the DB). */
@Component
public class ProcessingResultListener {

    private static final Logger log = LoggerFactory.getLogger(ProcessingResultListener.class);

    private final DocumentService documentService;

    public ProcessingResultListener(DocumentService documentService) {
        this.documentService = documentService;
    }

    @RabbitListener(queues = "${app.rabbitmq.ocr-result-queue}")
    public void onOcrResult(OcrResultMessage message) {
        log.info("Received OCR result for document {}", message.documentId());
        requireId(message.documentId());
        documentService.storeOcrResult(message.documentId(), message.text());
    }

    @RabbitListener(queues = "${app.rabbitmq.summary-queue}")
    public void onSummaryResult(SummaryResultMessage message) {
        log.info("Received summary result for document {} (success={})", message.documentId(), message.success());
        requireId(message.documentId());
        if (!message.success()) {
            log.warn("GenAI could not summarize document {}: {}", message.documentId(), message.error());
        }
        documentService.storeSummary(message.documentId(), message.summary(), message.success());
    }

    private static void requireId(Long id) {
        if (id == null) {
            throw new AmqpRejectAndDontRequeueException("result message without documentId");
        }
    }
}