package com.ccm.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Base exception carrying a stable, language-neutral error code and an HTTP status.
 * Thrown by application services; rendered as RFC 7807 problem+json by
 * {@link GlobalExceptionHandler}.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiException(HttpStatus status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
