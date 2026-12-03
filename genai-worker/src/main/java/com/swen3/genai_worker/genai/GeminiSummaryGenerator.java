package com.swen3.genai_worker.genai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.swen3.genai_worker.config.GeminiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Calls the Gemini generateContent endpoint. The API key is sent as a header and never logged. */
@Component
public class GeminiSummaryGenerator implements SummaryGenerator {

    private static final Logger log = LoggerFactory.getLogger(GeminiSummaryGenerator.class);

    private static final String PROMPT = """
            Summarize the following document in 3 to 5 sentences. \
            Answer in the language of the document and return only the summary.

            """;

    private final GeminiProperties properties;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    public GeminiSummaryGenerator(GeminiProperties properties) {
        this.properties = properties;
    }

    @Override
    public String summarize(String text) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new GenAiException("GEMINI_API_KEY is not configured");
        }
        String input = text.length() > properties.maxInputChars()
                ? text.substring(0, properties.maxInputChars())
                : text;

        Map<String, Object> body = Map.of("contents",
                List.of(Map.of("parts", List.of(Map.of("text", PROMPT + input)))));

        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(properties.baseUrl() + "/models/" + properties.model() + ":generateContent"))
                .timeout(Duration.ofSeconds(properties.timeoutSeconds()))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", properties.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {   // includes HttpTimeoutException
            throw new GenAiUnavailableException("could not reach Gemini: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GenAiUnavailableException("Gemini request was interrupted", e);
        }

        int status = response.statusCode();
        if (status == 429 || status >= 500) {
            log.warn("Gemini temporarily unavailable (status {})", status);
            throw new GenAiUnavailableException("Gemini answered " + status);
        }
        if (status / 100 != 2) {
            throw new GenAiException("Gemini rejected the request with status " + status);
        }
        return readSummary(response.body());
    }

    // response shape: {"candidates":[{"content":{"parts":[{"text":"..."}]}}]}
    private String readSummary(String responseBody) {
        try {
            GeminiResponse response = json.readValue(responseBody, GeminiResponse.class);
            String summary = response.candidates().getFirst().content().parts().getFirst().text();
            if (summary == null || summary.isBlank()) {
                throw new GenAiException("Gemini returned an empty summary");
            }
            return summary.strip();
        } catch (JacksonException | NullPointerException | java.util.NoSuchElementException e) {
            throw new GenAiException("unexpected Gemini response", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true) record GeminiResponse(List<Candidate> candidates) {}
    @JsonIgnoreProperties(ignoreUnknown = true) record Candidate(Content content) {}
    @JsonIgnoreProperties(ignoreUnknown = true) record Content(List<Part> parts) {}
    @JsonIgnoreProperties(ignoreUnknown = true) record Part(String text) {}
}