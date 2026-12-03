package com.swen3.genai_worker;

/** Result for swen3rest: the summary, or success=false with the reason. */
public record SummaryResultMessage(Long documentId, String summary, boolean success, String error) {
}