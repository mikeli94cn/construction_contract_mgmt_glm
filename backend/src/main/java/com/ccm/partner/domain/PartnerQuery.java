package com.ccm.partner.domain;

/**
 * Search criteria for partners. Partners are a shared directory of the organization:
 * every authenticated user of the organization may list them.
 */
public record PartnerQuery(Long organizationId, String keyword, PartnerType type, PartnerStatus status) {

    public PartnerQuery {
        if (organizationId == null) {
            throw new IllegalArgumentException("organizationId must not be null");
        }
        keyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
    }
}
