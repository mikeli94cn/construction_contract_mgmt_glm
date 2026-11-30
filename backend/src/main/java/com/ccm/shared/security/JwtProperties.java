package com.ccm.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT configuration. The secret must come from the environment (never hard-coded);
 * a missing/short secret fails fast at startup.
 */
@ConfigurationProperties(prefix = "ccm.security.jwt")
public record JwtProperties(String secret, int accessTokenTtlMinutes, int refreshTokenTtlDays, String issuer) {

    public JwtProperties {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT secret is not configured. Set CCM_JWT_SECRET / ccm.security.jwt.secret.");
        }
        if (secret.getBytes().length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes for HMAC-SHA256.");
        }
        if (accessTokenTtlMinutes <= 0 || refreshTokenTtlDays <= 0) {
            throw new IllegalStateException("JWT TTLs must be positive.");
        }
    }
}
