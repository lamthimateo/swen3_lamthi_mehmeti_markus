package com.swen3.integration;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;

/** Polling helper: the pipeline is asynchronous, so tests wait for a result instead of sleeping a fixed time. */
final class Await {

    private static final Duration INTERVAL = Duration.ofSeconds(1);

    private Await() {
    }

    /**
     * Calls {@code check} once per second until it returns a value.
     *
     * @throws AssertionError if nothing was found within {@link Env#TIMEOUT}; the message says what was awaited
     */
    static <T> T until(String description, Supplier<Optional<T>> check) {
        Instant deadline = Instant.now().plus(Env.TIMEOUT);
        RuntimeException lastError = null;
        while (Instant.now().isBefore(deadline)) {
            try {
                Optional<T> result = check.get();
                if (result.isPresent()) {
                    return result.get();
                }
                lastError = null;
            } catch (RuntimeException e) {
                lastError = e;   // e.g. a service that is still starting; keep trying until the deadline
            }
            sleep();
        }
        AssertionError error = new AssertionError("Timed out after " + Env.TIMEOUT.toSeconds() + "s waiting for: " + description
                + (lastError == null ? "" : " (last error: " + lastError + ")"));
        if (lastError != null) {
            error.initCause(lastError);
        }
        throw error;
    }

    private static void sleep() {
        try {
            Thread.sleep(INTERVAL.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting", e);
        }
    }
}
