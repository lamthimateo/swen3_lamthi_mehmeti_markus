package com.swen3.swen3rest.search;

import java.util.List;

/** Fuzzy full-text search over the OCR results the worker has indexed. */
public interface DocumentSearchClient {

    /**
     * @return ids of the matching documents, best match first; empty if nothing matches or nothing is indexed yet
     * @throws SearchUnavailableException if the search index could not be reached
     */
    List<Long> findDocumentIds(String query, int limit);

    /**
     * Changes the filename of an already indexed document, so a search for the new name finds it.
     * Does nothing if the document is not indexed (yet).
     *
     * @throws SearchUnavailableException if the search index could not be reached
     */
    void updateFilename(Long documentId, String filename);
}
