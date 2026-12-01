package com.ccm.partner.application;

import com.ccm.partner.domain.Partner;
import com.ccm.partner.domain.PartnerContact;
import com.ccm.partner.domain.PartnerStatus;
import com.ccm.partner.api.dto.PartnerDtos.PartnerContactResponse;
import com.ccm.partner.api.dto.PartnerDtos.PartnerResponse;

/** Explicit DTO mapping for partners (hand-written per the mapping decision in §2.2). */
final class PartnerDtoMapper {

    private PartnerDtoMapper() {
    }

    static PartnerResponse toResponse(Partner partner, boolean canEdit) {
        return new PartnerResponse(
                partner.getId(),
                partner.getCode(),
                partner.getName(),
                partner.getType().name(),
                partner.getTaxNo(),
                partner.getLegalRep(),
                partner.getContactPhone(),
                partner.getAddress(),
                partner.getBankName(),
                partner.getBankAccount(),
                partner.getStatus().name(),
                partner.isContractable(),
                canEdit,
                partner.getOrganizationId(),
                partner.getVersion(),
                partner.getCreatedAt(),
                partner.getUpdatedAt());
    }

    static PartnerContactResponse toResponse(PartnerContact contact) {
        return new PartnerContactResponse(
                contact.getId(),
                contact.getName(),
                contact.getPosition(),
                contact.getPhone(),
                contact.getEmail(),
                contact.isPrimary(),
                contact.getCreatedAt());
    }
}
