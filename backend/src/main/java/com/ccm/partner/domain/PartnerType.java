package com.ccm.partner.domain;

/**
 * Kind of business partner (docs/ARCHITECTURE.md §4 V3). {@code OWNER} denotes the
 * client / employer side (main contracts), the others are counterparties of subcontracts.
 */
public enum PartnerType {
    SUPPLIER, SUBCONTRACTOR, CONSULTANT, OWNER, OTHER
}
