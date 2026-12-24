package com.codeatlas.api.parser;

/**
 * Raised when the isolated parser subprocess fails to execute or returns invalid JSON.
 */
public class ParserException extends RuntimeException {

    public ParserException(String message) {
        super(message);
    }

    public ParserException(String message, Throwable cause) {
        super(message, cause);
    }
}
