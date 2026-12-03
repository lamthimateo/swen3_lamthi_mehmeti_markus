package com.swen3.swen3rest.messaging;

/** Summary result from genai-worker. Field names must match genai-worker's SummaryResultMessage. */
public record SummaryResultMessage(Long documentId, String summary, boolean success, String error) {
}