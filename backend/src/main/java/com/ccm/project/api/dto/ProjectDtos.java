package com.ccm.project.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import com.ccm.project.domain.ProjectRole;

/** Project endpoints payloads. */
public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record ProjectCreateRequest(
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_.-]+$",
                    message = "code may contain letters, digits, dot, underscore and dash only")
            String code,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 128) String owner,
            @Size(max = 255) String location,
            LocalDate startDate,
            LocalDate plannedEndDate,
            @DecimalMin(value = "0.00", message = "budget must not be negative")
            @Digits(integer = 16, fraction = 2, message = "budget allows at most 16 integer and 2 decimal digits")
            BigDecimal budgetAmount,
            @Size(max = 3) String budgetCurrency,
            @Size(max = 1000) String description) {
    }

    /** Full update of the editable details. {@code version} is the optimistic-locking token. */
    public record ProjectUpdateRequest(
            @NotNull(message = "version is required") Long version,
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_.-]+$",
                    message = "code may contain letters, digits, dot, underscore and dash only")
            String code,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 128) String owner,
            @Size(max = 255) String location,
            LocalDate startDate,
            LocalDate plannedEndDate,
            @DecimalMin(value = "0.00", message = "budget must not be negative")
            @Digits(integer = 16, fraction = 2, message = "budget allows at most 16 integer and 2 decimal digits")
            BigDecimal budgetAmount,
            @Size(max = 3) String budgetCurrency,
            @Size(max = 1000) String description) {
    }

    /** ACTIVE or COMPLETED (cancelling is DELETE /projects/{id}). */
    public record ProjectStatusRequest(@NotBlank String status) {
    }

    public record ProjectResponse(
            Long id,
            String code,
            String name,
            String owner,
            String location,
            LocalDate startDate,
            LocalDate plannedEndDate,
            String status,
            BigDecimal budgetAmount,
            String budgetCurrency,
            String description,
            Long organizationId,
            /** Project role of the caller (null when an administrator without membership). */
            String myRole,
            /** Whether the caller may modify the project (administrator or project manager). */
            boolean canEdit,
            Long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ProjectMemberRequest(@NotNull Long userId, @NotNull ProjectRole projectRole) {
    }

    public record ProjectMemberRoleRequest(@NotNull ProjectRole projectRole) {
    }

    public record ProjectMemberResponse(
            Long userId,
            String username,
            String fullName,
            String projectRole,
            String userStatus,
            Instant joinedAt) {
    }
}
