package com.swen3.genai_worker.genai;

public interface SummaryGenerator {

    /**
     * @throws GenAiException            if the request can never succeed (bad request, wrong key, empty answer)
     * @throws GenAiUnavailableException if the API is temporarily unavailable (rate limit, server error, timeout)
     */
    String summarize(String text);
}