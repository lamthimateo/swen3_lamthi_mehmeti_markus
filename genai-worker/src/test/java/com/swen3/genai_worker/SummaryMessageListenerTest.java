package com.swen3.genai_worker;

import com.swen3.genai_worker.genai.GenAiException;
import com.swen3.genai_worker.genai.GenAiUnavailableException;
import com.swen3.genai_worker.genai.SummaryGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SummaryMessageListenerTest {

    @Mock SummaryGenerator generator;
    @Mock SummaryResultPublisher publisher;
    @InjectMocks SummaryMessageListener listener;

    @Test
    void publishesSummaryOnSuccess() {
        when(generator.summarize("text")).thenReturn("summary");
        listener.onMessage(new OcrCompletedMessage(1L, "a.pdf", "text"));
        verify(publisher).publish(new SummaryResultMessage(1L, "summary", true, null));
    }

    @Test
    void emptyTextIsReportedWithoutCallingGemini() {
        listener.onMessage(new OcrCompletedMessage(2L, "a.pdf", "  "));
        verifyNoInteractions(generator);
        verify(publisher).publish(new SummaryResultMessage(2L, null, false, "no text recognised"));
    }

    @Test
    void permanentErrorIsReportedAsFailed() {
        when(generator.summarize(anyString())).thenThrow(new GenAiException("bad request"));
        listener.onMessage(new OcrCompletedMessage(3L, "a.pdf", "text"));
        verify(publisher).publish(new SummaryResultMessage(3L, null, false, "bad request"));
    }

    @Test
    void temporaryErrorIsRethrownForRetry() {
        when(generator.summarize(anyString())).thenThrow(new GenAiUnavailableException("429"));
        assertThatThrownBy(() -> listener.onMessage(new OcrCompletedMessage(4L, "a.pdf", "text")))
                .isInstanceOf(GenAiUnavailableException.class);
        verifyNoInteractions(publisher);
    }

    @Test
    void messageWithoutIdIsRejected() {
        assertThatThrownBy(() -> listener.onMessage(new OcrCompletedMessage(null, "a.pdf", "text")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }
}