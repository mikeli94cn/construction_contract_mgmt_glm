package com.ccm.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Organization payloads. */
public final class OrganizationDtos {

    private OrganizationDtos() {
    }

    public record OrganizationCreateRequest(
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String code,
            @NotBlank @Size(max = 128) String name) {
    }

    public record OrganizationUpdateRequest(
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String code,
            @NotBlank @Size(max = 128) String name) {
    }

    public record OrganizationResponse(Long id, String code, String name, String status,
                                       Long version, Instant createdAt, Instant updatedAt) {
    }
}
