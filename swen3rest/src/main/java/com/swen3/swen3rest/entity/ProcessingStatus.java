package com.swen3.swen3rest.entity;

/** Where a document is in the asynchronous pipeline. */
public enum ProcessingStatus {
    UPLOADED,     // stored, OCR job queued
    OCR_DONE,     // text recognised, summary pending
    SUMMARIZED,   // summary stored
    FAILED        // summary could not be created
}