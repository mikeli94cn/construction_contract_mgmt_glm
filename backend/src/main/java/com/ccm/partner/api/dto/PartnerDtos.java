package com.ccm.partner.api.dto;

import com.ccm.partner.domain.PartnerType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Partner endpoints payloads. */
public final class PartnerDtos {

    private PartnerDtos() {
    }

    public record PartnerCreateRequest(
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_.-]+$",
                    message = "code may contain letters, digits, dot, underscore and dash only")
            String code,
            @NotBlank @Size(max = 128) String name,
            @NotNull PartnerType type,
            @Size(max = 32) String taxNo,
            @Size(max = 64) String legalRep,
            @Size(max = 32) String contactPhone,
            @Size(max = 255) String address,
            @Size(max = 128) String bankName,
            @Size(max = 64) String bankAccount) {
    }

    /** Full update of the details. {@code version} is the optimistic-locking token. */
    public record PartnerUpdateRequest(
            @NotNull(message = "version is required") Long version,
            @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_.-]+$",
                    message = "code may contain letters, digits, dot, underscore and dash only")
            String code,
            @NotBlank @Size(max = 128) String name,
            @NotNull PartnerType type,
            @Size(max = 32) String taxNo,
            @Size(max = 64) String legalRep,
            @Size(max = 32) String contactPhone,
            @Size(max = 255) String address,
            @Size(max = 128) String bankName,
            @Size(max = 64) String bankAccount) {
    }

    public record PartnerStatusRequest(@NotBlank String status) {
    }

    public record PartnerResponse(
            Long id,
            String code,
            String name,
            String type,
            String taxNo,
            String legalRep,
            String contactPhone,
            String address,
            String bankName,
            String bankAccount,
            String status,
            /** True when the partner may be selected for new contracts (status ACTIVE). */
            boolean contractable,
            /** Whether the caller may modify the partner (ADMIN / CONTRACT_MANAGER of the organization). */
            boolean canEdit,
            Long organizationId,
            Long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record PartnerContactRequest(
            @NotBlank @Size(max = 128) String name,
            @Size(max = 64) String position,
            @Size(max = 32) String phone,
            @Email @Size(max = 128) String email,
            Boolean isPrimary) {
    }

    public record PartnerContactResponse(
            Long id,
            String name,
            String position,
            String phone,
            String email,
            boolean isPrimary,
            Instant createdAt) {
    }
}
