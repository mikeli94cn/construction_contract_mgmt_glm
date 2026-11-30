package com.ccm.shared.error;

import java.time.Instant;
import java.util.Map;

/**
 * RFC 7807-style error payload. {@code code} is the stable machine-readable
 * error code; {@code errors} holds per-field validation messages when present.
 */
public record ErrorResponse(
        String code,
        String title,
        int status,
        String detail,
        String path,
        Instant timestamp,
        Map<String, String> errors
) {
}
