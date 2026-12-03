package com.swen3.genai_worker.genai;

/** Temporary failure: the message is retried. */
public class GenAiUnavailableException extends RuntimeException {
    public GenAiUnavailableException(String message) { super(message); }
    public GenAiUnavailableException(String message, Throwable cause) { super(message, cause); }
}