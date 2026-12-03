package com.swen3.swen3rest.messaging;

/** OCR result from ocr-worker (ocr-completed exchange). Field names must match ocr-worker's IndexJobMessage. */
public record OcrResultMessage(Long documentId, String filename, String text) {
}