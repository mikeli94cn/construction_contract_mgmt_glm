package com.ccm.partner.application;

import com.ccm.partner.domain.Partner;
import com.ccm.partner.domain.PartnerRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-model query service — the entry point other modules use to read partners
 * (docs/ARCHITECTURE.md §2.3). Partners of other organizations are invisible, mirroring
 * the API behavior.
 */
@Service
@Transactional(readOnly = true)
public class PartnerQueryService {

    private final PartnerRepository partners;

    public PartnerQueryService(PartnerRepository partners) {
        this.partners = partners;
    }

    public Optional<PartnerSummary> findPartner(Long organizationId, Long partnerId) {
        return partners.findById(partnerId)
                .filter(partner -> Objects.equals(partner.getOrganizationId(), organizationId))
                .map(PartnerQueryService::toSummary);
    }

    /** Partners with the given ids, restricted to {@code organizationId} (others are absent). */
    public Map<Long, PartnerSummary> findPartners(Long organizationId, Collection<Long> ids) {
        Map<Long, PartnerSummary> result = new LinkedHashMap<>();
        for (Partner partner : partners.findByIdIn(organizationId, ids)) {
            result.put(partner.getId(), toSummary(partner));
        }
        return result;
    }

    private static PartnerSummary toSummary(Partner partner) {
        return new PartnerSummary(partner.getId(), partner.getCode(), partner.getName(), partner.getType(),
                partner.getStatus(), partner.getOrganizationId());
    }
}
