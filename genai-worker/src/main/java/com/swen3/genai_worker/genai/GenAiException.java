package com.swen3.genai_worker.genai;

/** Permanent failure: retrying the same request will not help. */
public class GenAiException extends RuntimeException {
    public GenAiException(String message) { super(message); }
    public GenAiException(String message, Throwable cause) { super(message, cause); }
}