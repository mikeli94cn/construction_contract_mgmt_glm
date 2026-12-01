package com.ccm.partner.domain;

import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.NotFoundException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import static com.ccm.shared.error.BusinessException.validation;

/**
 * Business partner aggregate root (suppliers, subcontractors, consultants, owners).
 * Enforces the business rules:
 * <ul>
 *   <li>details and contacts are frozen once the partner is {@link PartnerStatus#BLACKLISTED};</li>
 *   <li>at most one primary contact — assigning a new one demotes the previous;</li>
 *   <li>status transitions follow {@link PartnerStatus}.</li>
 * </ul>
 */
@Entity
@Table(name = "business_partner")
@EntityListeners(AuditingEntityListener.class)
public class Partner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Tenant scope (decision A8); referenced by id only (ADR-0005). */
    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "partner_type", nullable = false, length = 16)
    private PartnerType type;

    @Column(name = "tax_no", length = 32)
    private String taxNo;

    @Column(name = "legal_rep", length = 64)
    private String legalRep;

    @Column(name = "contact_phone", length = 32)
    private String contactPhone;

    @Column(length = 255)
    private String address;

    @Column(name = "bank_name", length = 128)
    private String bankName;

    @Column(name = "bank_account", length = 64)
    private String bankAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PartnerStatus status = PartnerStatus.ACTIVE;

    @Version
    @Column(nullable = false)
    private Long version;

    @CreatedBy
    @Column(name = "created_by", length = 64)
    private String createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedBy
    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "partner", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PartnerContact> contacts = new ArrayList<>();

    protected Partner() {
    }

    public Partner(Long organizationId) {
        if (organizationId == null) {
            throw new IllegalArgumentException("organizationId must not be null");
        }
        this.organizationId = organizationId;
    }

    // -- details -----------------------------------------------------------------------------

    /** Replaces the editable details; blank optional fields become null. */
    public void updateDetails(String code, String name, PartnerType type, String taxNo, String legalRep,
                              String contactPhone, String address, String bankName, String bankAccount) {
        requireNotBlacklisted();
        if (type == null) {
            throw validation("partner type must not be blank");
        }
        this.code = requireText(code, "code");
        this.name = requireText(name, "name");
        this.type = type;
        this.taxNo = blankToNull(taxNo);
        this.legalRep = blankToNull(legalRep);
        this.contactPhone = blankToNull(contactPhone);
        this.address = blankToNull(address);
        this.bankName = blankToNull(bankName);
        this.bankAccount = blankToNull(bankAccount);
    }

    /** True when the partner may be selected for new contracts. */
    public boolean isContractable() {
        return status == PartnerStatus.ACTIVE;
    }

    /**
     * Applies a status transition; setting the current status again is a no-op.
     * ACTIVE ⇄ SUSPENDED, → BLACKLISTED from both, BLACKLISTED → SUSPENDED only.
     */
    public void changeStatus(PartnerStatus target) {
        if (target == null) {
            throw new IllegalArgumentException("target status must not be null");
        }
        if (target == status) {
            return;
        }
        switch (status) {
            case ACTIVE, SUSPENDED -> { /* both other states are reachable */ }
            case BLACKLISTED -> {
                if (target != PartnerStatus.SUSPENDED) {
                    throw new BusinessException(ErrorCodes.INVALID_STATE,
                            "A blacklisted partner can only be moved to SUSPENDED");
                }
            }
        }
        status = target;
    }

    // -- contacts ----------------------------------------------------------------------------

    public PartnerContact addContact(String name, String position, String phone, String email, boolean primary) {
        requireNotBlacklisted();
        if (primary) {
            demotePrimaryContact();
        }
        PartnerContact contact = new PartnerContact(this, name, position, phone, email, primary);
        contacts.add(contact);
        return contact;
    }

    public void updateContact(Long contactId, String name, String position, String phone, String email,
                              boolean primary) {
        requireNotBlacklisted();
        PartnerContact contact = requireContact(contactId);
        if (primary && !contact.isPrimary()) {
            demotePrimaryContact();
        }
        contact.changeDetails(name, position, phone, email, primary);
    }

    public void removeContact(Long contactId) {
        requireNotBlacklisted();
        contacts.remove(requireContact(contactId));
    }

    public Optional<PartnerContact> findContact(Long contactId) {
        return contactId == null ? Optional.empty()
                : contacts.stream().filter(c -> contactId.equals(c.getId())).findFirst();
    }

    private PartnerContact requireContact(Long contactId) {
        return findContact(contactId)
                .orElseThrow(() -> new NotFoundException("Contact", contactId));
    }

    private void demotePrimaryContact() {
        contacts.stream().filter(PartnerContact::isPrimary).forEach(PartnerContact::demote);
    }

    private void requireNotBlacklisted() {
        if (status == PartnerStatus.BLACKLISTED) {
            throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "Partner is blacklisted and can no longer be modified");
        }
    }

    // -- helpers -----------------------------------------------------------------------------

    static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw validation("Partner %s must not be blank".formatted(field));
        }
        return value.trim();
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // -- accessors ---------------------------------------------------------------------------

    public Long getId() {
        return id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public PartnerType getType() {
        return type;
    }

    public String getTaxNo() {
        return taxNo;
    }

    public String getLegalRep() {
        return legalRep;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public String getAddress() {
        return address;
    }

    public String getBankName() {
        return bankName;
    }

    public String getBankAccount() {
        return bankAccount;
    }

    public PartnerStatus getStatus() {
        return status;
    }

    public List<PartnerContact> getContacts() {
        return contacts;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
