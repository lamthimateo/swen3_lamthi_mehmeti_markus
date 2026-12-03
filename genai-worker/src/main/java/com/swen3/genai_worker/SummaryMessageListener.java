package com.swen3.genai_worker;

import com.swen3.genai_worker.genai.GenAiException;
import com.swen3.genai_worker.genai.SummaryGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Takes OCR results, asks Gemini for a summary and sends the result to swen3rest. */
@Component
public class SummaryMessageListener {

    private static final Logger log = LoggerFactory.getLogger(SummaryMessageListener.class);

    private final SummaryGenerator generator;
    private final SummaryResultPublisher publisher;

    public SummaryMessageListener(SummaryGenerator generator, SummaryResultPublisher publisher) {
        this.generator = generator;
        this.publisher = publisher;
    }

    @RabbitListener(queues = "${app.rabbitmq.genai-queue}")
    public void onMessage(OcrCompletedMessage message) {
        log.info("Received GenAI job: documentId={}", message.documentId());
        if (message.documentId() == null) {
            throw new AmqpRejectAndDontRequeueException("GenAI job without documentId");
        }
        if (message.text() == null || message.text().isBlank()) {
            log.warn("Document {} has no OCR text, no summary created", message.documentId());
            publisher.publish(new SummaryResultMessage(message.documentId(), null, false, "no text recognised"));
            return;
        }
        try {
            String summary = generator.summarize(message.text());
            log.info("Summary created for document {} ({} characters)", message.documentId(), summary.length());
            publisher.publish(new SummaryResultMessage(message.documentId(), summary, true, null));
        } catch (GenAiException e) {
            // permanent: tell swen3rest and do not retry
            log.error("Summary failed for document {}: {}", message.documentId(), e.getMessage());
            publisher.publish(new SummaryResultMessage(message.documentId(), null, false, e.getMessage()));
        }
        // GenAiUnavailableException is not caught: Spring retries the message (see application.yaml)
    }
}