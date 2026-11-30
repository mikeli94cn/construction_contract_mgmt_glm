package com.ccm.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Role payloads. */
public final class RoleDtos {

    private RoleDtos() {
    }

    public record RoleCreateRequest(
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Z][A-Z_]*$", message = "code must be UPPER_SNAKE_CASE")
            String code,
            @NotBlank @Size(max = 64) String name,
            @Size(max = 255) String description) {
    }

    public record RoleResponse(Long id, String code, String name, String description) {
    }
}
