package com.swen3.genai_worker;

/** OCR result published by ocr-worker on the ocr-completed exchange. Field names must match its IndexJobMessage. */
public record OcrCompletedMessage(Long documentId, String filename, String text) {
}