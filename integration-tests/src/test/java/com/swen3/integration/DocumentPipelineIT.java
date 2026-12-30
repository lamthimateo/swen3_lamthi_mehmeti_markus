package com.swen3.integration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * User story: "I upload a PDF, and after a short while I can find it by a word in its text."
 *
 * <p>Covers the whole chain through the real services: REST API, MinIO, RabbitMQ, OCR worker
 * (Ghostscript + Tesseract), Elasticsearch, PostgreSQL and, if enabled, the GenAI worker.
 */
class DocumentPipelineIT {

    private final ApiClient api = new ApiClient();

    @Test
    void uploadedPdfIsRecognisedIndexedSearchableAndCanBeDeleted() throws IOException {
        String filename = "HelloWorld-" + UUID.randomUUID() + ".pdf";

        // 1. upload
        ApiClient.Reply created = api.upload(filename, helloWorldPdf());
        assertThat(created.status()).as("upload response: %s", created.raw()).isEqualTo(201);
        assertThat(created.location()).isNotBlank();
        long id = ((Number) created.object().get("id")).longValue();
        assertThat(created.object().get("filename")).isEqualTo(filename);

        try {
            // 2. OCR worker -> index queue -> Elasticsearch: the word "Hello" finds the document
            Await.until("document " + id + " to show up in the search for 'Hello'", () ->
                    api.search("Hello").list().stream()
                            .filter(hit -> ((Number) hit.get("id")).longValue() == id)
                            .findFirst());

            // 3. OCR worker -> result queue -> database: the recognised text is stored with the document
            var recognised = Await.until("the OCR text of document " + id + " in the database", () -> {
                var document = api.get("/api/documents/" + id).object();
                String text = (String) document.get("ocrText");
                return text != null && text.contains("Hello") ? Optional.of(document) : Optional.<Map<String, Object>>empty();
            });
            assertThat((String) recognised.get("ocrText")).contains("World");
            assertThat(recognised.get("processingStatus")).isIn("OCR_DONE", "SUMMARIZED", "FAILED");
            assertThat((String) recognised.get("storagePath")).isEqualTo(id + "/" + filename);

            // 4. GenAI worker -> summary queue -> database (only with a real Gemini key)
            if (Env.EXPECT_SUMMARY) {
                var summarised = Await.until("the summary of document " + id, () -> {
                    var document = api.get("/api/documents/" + id).object();
                    return "SUMMARIZED".equals(document.get("processingStatus")) ? Optional.of(document) : Optional.<Map<String, Object>>empty();
                });
                assertThat((String) summarised.get("summary")).isNotBlank();
            }

            // 5. fuzzy search: a typo in the search term still finds the document
            assertThat(api.search("Helo").list())
                    .as("fuzzy search for 'Helo'")
                    .anyMatch(hit -> ((Number) hit.get("id")).longValue() == id);

            // 6. rename: the new name is returned and stored
            String renamed = "Renamed-" + filename;
            ApiClient.Reply renameReply = api.rename(id, renamed);
            assertThat(renameReply.status()).as("rename response: %s", renameReply.raw()).isEqualTo(200);
            assertThat(renameReply.object().get("filename")).isEqualTo(renamed);
            assertThat(api.get("/api/documents/" + id).object().get("filename")).isEqualTo(renamed);

            // 7. the document is listed with the other documents
            assertThat(api.get("/api/documents?size=100&sort=id,desc").raw()).contains("\"id\":" + id);
        } finally {
            // 8. delete: the document disappears from the API and from the search
            assertThat(api.delete(id).status()).isEqualTo(204);
        }
        assertThat(api.get("/api/documents/" + id).status()).isEqualTo(404);
        Set<Long> hitsAfterDelete = new java.util.HashSet<>();
        api.search("Hello").list().forEach(hit -> hitsAfterDelete.add(((Number) hit.get("id")).longValue()));
        assertThat(hitsAfterDelete).doesNotContain(id);
    }

    @Test
    void renameWithBlankNameIsRejected() {
        assertThat(api.rename(1, "   ").status()).isEqualTo(400);
    }

    @Test
    void emptyUploadIsRejected() {
        ApiClient.Reply reply = api.upload("empty.pdf", new byte[0]);

        assertThat(reply.status()).isEqualTo(400);
    }

    @Test
    void blankSearchTermIsRejected() {
        assertThat(api.get("/api/documents/search?q=%20").status()).isEqualTo(400);
    }

    @Test
    void unknownDocumentIsReportedAs404() {
        assertThat(api.get("/api/documents/999999999").status()).isEqualTo(404);
    }

    private static byte[] helloWorldPdf() throws IOException {
        try (InputStream in = DocumentPipelineIT.class.getResourceAsStream("/HelloWorld.pdf")) {
            if (in == null) {
                throw new IllegalStateException("HelloWorld.pdf is missing from src/test/resources");
            }
            return in.readAllBytes();
        }
    }
}
