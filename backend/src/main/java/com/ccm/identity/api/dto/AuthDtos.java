package com.ccm.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/** Auth endpoint payloads. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
    }

    public record MeResponse(Long id, String username, String fullName, String email, String phone,
                             String status, Long organizationId, String organizationName, List<String> roles) {
    }
}
