package com.ccm.partner.application;

import com.ccm.partner.domain.PartnerStatus;
import com.ccm.partner.domain.PartnerType;

/**
 * Read model other modules use to reference partners — Phase 4 contracts will resolve
 * their counterparty through it (ADR-0005: cross-module reads go through the owning
 * module's query service, never through its repositories).
 */
public record PartnerSummary(Long id, String code, String name, PartnerType type, PartnerStatus status,
                             Long organizationId) {

    public boolean isContractable() {
        return status == PartnerStatus.ACTIVE;
    }
}
