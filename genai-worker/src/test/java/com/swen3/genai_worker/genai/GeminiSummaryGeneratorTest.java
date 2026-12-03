package com.swen3.genai_worker.genai;

import com.sun.net.httpserver.HttpServer;
import com.swen3.genai_worker.config.GeminiProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs against a local HTTP server that plays Gemini, so no real API key is needed. */
class GeminiSummaryGeneratorTest {

    private HttpServer server;
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> apiKeyHeader = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response = """
            {"candidates":[{"content":{"parts":[{"text":"  A short summary.  "}]}}]}""";

    @BeforeEach
    void startFakeGemini() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            apiKeyHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private GeminiSummaryGenerator generator(String key, int maxChars) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        return new GeminiSummaryGenerator(new GeminiProperties(key, "test-model", url, maxChars, 5));
    }

    @Test
    void returnsStrippedSummaryAndSendsKeyAsHeader() {
        String summary = generator("secret", 1000).summarize("Hello World");

        assertThat(summary).isEqualTo("A short summary.");
        assertThat(path.get()).isEqualTo("/models/test-model:generateContent");
        assertThat(apiKeyHeader.get()).isEqualTo("secret");
        assertThat(body.get()).contains("Hello World");
    }

    @Test
    void rateLimitIsTemporary() {
        status = 429;
        assertThatThrownBy(() -> generator("secret", 1000).summarize("text"))
                .isInstanceOf(GenAiUnavailableException.class);
    }

    @Test
    void serverErrorIsTemporary() {
        status = 503;
        assertThatThrownBy(() -> generator("secret", 1000).summarize("text"))
                .isInstanceOf(GenAiUnavailableException.class);
    }

    @Test
    void wrongKeyIsPermanent() {
        status = 403;
        assertThatThrownBy(() -> generator("wrong", 1000).summarize("text"))
                .isInstanceOf(GenAiException.class);
    }

    @Test
    void missingKeyIsPermanentAndSendsNothing() {
        assertThatThrownBy(() -> generator("", 1000).summarize("text"))
                .isInstanceOf(GenAiException.class);
        assertThat(path.get()).isNull();
    }

    @Test
    void emptyAnswerIsPermanent() {
        response = "{\"candidates\":[]}";
        assertThatThrownBy(() -> generator("secret", 1000).summarize("text"))
                .isInstanceOf(GenAiException.class);
    }

    @Test
    void longTextIsCut() {
        generator("secret", 5).summarize("abcdefghij");
        assertThat(body.get()).contains("abcde").doesNotContain("abcdef");
    }
}