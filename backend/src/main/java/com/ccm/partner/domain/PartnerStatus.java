package com.ccm.partner.domain;

/**
 * Lifecycle of a business partner. Only {@link #ACTIVE} partners may be selected for
 * new contracts.
 *
 * <pre>
 * ACTIVE ⇄ SUSPENDED → BLACKLISTED → SUSPENDED (deliberate demotion; never directly back to ACTIVE)
 * </pre>
 */
public enum PartnerStatus {
    ACTIVE, SUSPENDED, BLACKLISTED
}
