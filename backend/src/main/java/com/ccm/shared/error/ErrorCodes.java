package com.ccm.shared.error;

/**
 * Stable machine-readable error codes. Language-neutral on purpose:
 * the frontend maps codes to localized messages (i18n), see A7 in docs/ARCHITECTURE.md.
 */
public final class ErrorCodes {

    private ErrorCodes() {
    }

    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String BAD_REQUEST = "BAD_REQUEST";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String TOKEN_EXPIRED = "TOKEN_EXPIRED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String CONFLICT = "CONFLICT";
    public static final String DUPLICATE = "DUPLICATE";
    public static final String VERSION_CONFLICT = "VERSION_CONFLICT";
    public static final String INVALID_STATE = "INVALID_STATE";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
}
