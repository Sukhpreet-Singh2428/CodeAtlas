package com.codeatlas.api.ingestion;

import org.springframework.http.HttpStatus;

/**
 * Raised when an uploaded archive violates format, size, structure, or security checks.
 */
public class ArchiveSecurityException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus httpStatus;

    public ArchiveSecurityException(String errorCode, HttpStatus httpStatus, String message) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public ArchiveSecurityException(String errorCode, HttpStatus httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
