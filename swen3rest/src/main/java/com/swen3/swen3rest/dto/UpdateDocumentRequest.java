package com.swen3.swen3rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Input for PUT /api/documents/{id}: the metadata of a document that may be changed.
 * The limit matches the filename column and the UI.
 */
public record UpdateDocumentRequest(
        @NotBlank
        @Size(max = 255)
        String filename
) {
    // trim before validation, so "  " is rejected as blank and " report.pdf " is stored as "report.pdf"
    public UpdateDocumentRequest {
        filename = filename == null ? null : filename.strip();
    }
}
