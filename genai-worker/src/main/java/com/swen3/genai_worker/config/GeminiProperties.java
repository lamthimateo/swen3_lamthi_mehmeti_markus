package com.swen3.genai_worker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bound from app.gemini.*; the key comes from the GEMINI_API_KEY environment variable. */
@ConfigurationProperties(prefix = "app.gemini")
public record GeminiProperties(String apiKey, String model, String baseUrl, int maxInputChars, int timeoutSeconds) {
}