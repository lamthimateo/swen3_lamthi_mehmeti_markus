package com.swen3.batch_service.parser;

import com.swen3.batch_service.entity.AccessAction;

import java.time.Instant;

/** One {@code <entry>} of an access log, already converted to Java types. */
public record ParsedEntry(Long documentId, String username, AccessAction action, Instant timestamp, String clientIp) {
}
