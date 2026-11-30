package com.ccm.identity.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** User management payloads. */
public final class UserDtos {

    private UserDtos() {
    }

    public record UserCreateRequest(
            @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "^[a-zA-Z0-9_.-]+$",
                    message = "username may contain letters, digits, dot, underscore and dash only")
            String username,
            @NotBlank @Size(min = 8, max = 64, message = "password must be between 8 and 64 characters")
            String password,
            @NotBlank @Size(max = 128) String fullName,
            @Email @Size(max = 128) String email,
            @Size(max = 32) String phone,
            @NotNull Long organizationId,
            @NotEmpty List<String> roleCodes) {
    }

    public record UserUpdateRequest(
            @NotBlank @Size(max = 128) String fullName,
            @Email @Size(max = 128) String email,
            @Size(max = 32) String phone,
            List<String> roleCodes) {
    }

    public record UserRolesRequest(@NotEmpty List<String> roleCodes) {
    }

    public record UserStatusRequest(@NotBlank String status) {
    }

    /** Directory entry visible to every signed-in user (no contact details, no roles). */
    public record UserDirectoryEntry(Long id, String username, String fullName) {
    }

    public record UserResponse(Long id, String username, String fullName, String email, String phone,
                               String status, Long organizationId, String organizationName,
                               List<String> roles, Long version, Instant createdAt, Instant updatedAt) {
    }
}
