package com.swen3.batch_service.parser;

import java.util.List;

/** The content of one access-log file. */
public record ParsedAccessLog(String sourceSystem, List<ParsedEntry> entries) {
}
