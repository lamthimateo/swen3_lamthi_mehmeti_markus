package com.swen3.swen3rest.messaging;

import com.swen3.swen3rest.service.DocumentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProcessingResultListenerTest {

    @Mock DocumentService documentService;
    @InjectMocks ProcessingResultListener listener;

    @Test
    void ocrResultIsStored() {
        listener.onOcrResult(new OcrResultMessage(1L, "a.pdf", "Hello"));
        verify(documentService).storeOcrResult(1L, "Hello");
    }

    @Test
    void summaryResultIsStored() {
        listener.onSummaryResult(new SummaryResultMessage(2L, "sum", true, null));
        verify(documentService).storeSummary(2L, "sum", true);
    }

    @Test
    void failedSummaryIsPassedOn() {
        listener.onSummaryResult(new SummaryResultMessage(3L, null, false, "403"));
        verify(documentService).storeSummary(3L, null, false);
    }

    @Test
    void messageWithoutIdIsRejected() {
        assertThatThrownBy(() -> listener.onOcrResult(new OcrResultMessage(null, "a.pdf", "x")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(documentService);
    }
}