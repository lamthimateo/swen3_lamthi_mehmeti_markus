package com.swen3.integration;

import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Minimal client for the REST API of the running stack, built on the JDK HTTP client. */
final class ApiClient {

    /** Status code and parsed JSON body of a response ({@code body} is null when the response had none). */
    record Reply(int status, String location, Object body, String raw) {

        @SuppressWarnings("unchecked")
        Map<String, Object> object() {
            return (Map<String, Object>) body;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> list() {
            return (List<Map<String, Object>>) body;
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    Reply upload(String filename, byte[] content) {
        String boundary = "----swen3-it-" + UUID.randomUUID();
        byte[] body = multipart(boundary, filename, content);
        HttpRequest request = HttpRequest.newBuilder(URI.create(Env.API + "/api/documents"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(BodyPublishers.ofByteArray(body))
                .build();
        return send(request);
    }

    Reply get(String path) {
        return send(HttpRequest.newBuilder(URI.create(Env.API + path)).GET().build());
    }

    Reply search(String term) {
        return get("/api/documents/search?q=" + URLEncoder.encode(term, StandardCharsets.UTF_8));
    }

    Reply rename(long id, String filename) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(Env.API + "/api/documents/" + id))
                .header("Content-Type", "application/json")
                .PUT(BodyPublishers.ofString("{\"filename\":\"" + filename + "\"}"))
                .build();
        return send(request);
    }

    Reply delete(long id) {
        return send(HttpRequest.newBuilder(URI.create(Env.API + "/api/documents/" + id)).DELETE().build());
    }

    private Reply send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, BodyHandlers.ofString());
            String raw = response.body();
            Object parsed = raw == null || raw.isBlank() ? null : json.readValue(raw, Object.class);
            return new Reply(response.statusCode(), response.headers().firstValue("Location").orElse(null), parsed, raw);
        } catch (IOException e) {
            throw new IllegalStateException("cannot reach " + request.uri() + " - is the stack running? (" + e + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        }
    }

    private static byte[] multipart(String boundary, String filename, byte[] content) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(("--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                    + "Content-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(content);
            out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);   // cannot happen with a ByteArrayOutputStream
        }
    }
}
