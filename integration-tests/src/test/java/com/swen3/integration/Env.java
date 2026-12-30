package com.swen3.integration;

import java.nio.file.Path;
import java.time.Duration;

/** Where the running stack can be reached. Every value can be overridden with -Dit.xxx=... on the Maven command line. */
final class Env {

    /** REST API as published by docker compose (host port 8080). */
    static final String API = System.getProperty("it.api", "http://localhost:8080");

    /** How long a test waits for an asynchronous step (OCR, indexing, batch run) before it fails. */
    static final Duration TIMEOUT = Duration.ofSeconds(Long.getLong("it.timeout.seconds", 120));

    /** Folder that docker compose mounts into the batch service; contains input/, archive/ and error/. */
    static final Path BATCH_DIR = Path.of(System.getProperty("it.batch.dir", "../batch-data"));

    static final String DB_URL = System.getProperty("it.db.url", "jdbc:postgresql://localhost:5433/swen3db");
    static final String DB_USER = System.getProperty("it.db.user", "postgres");
    static final String DB_PASSWORD = System.getProperty("it.db.password", "postgres");

    /** Set -Dit.expect.summary=true when the stack has a real GEMINI_API_KEY; otherwise the summary step is not checked. */
    static final boolean EXPECT_SUMMARY = Boolean.getBoolean("it.expect.summary");

    private Env() {
    }
}
