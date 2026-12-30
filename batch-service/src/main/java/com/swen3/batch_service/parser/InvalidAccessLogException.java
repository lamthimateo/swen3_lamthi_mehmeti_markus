package com.swen3.batch_service.parser;

/** The file is not a valid access log (not XML, or it breaks the XSD). Retrying cannot fix it. */
public class InvalidAccessLogException extends RuntimeException {

    public InvalidAccessLogException(String message, Throwable cause) {
        super(message, cause);
    }

    public InvalidAccessLogException(String message) {
        super(message);
    }
}
