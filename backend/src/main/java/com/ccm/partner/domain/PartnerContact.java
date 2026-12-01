package com.ccm.partner.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A contact person of a business partner. Part of the {@link Partner} aggregate: it is
 * only created/changed/removed through the aggregate, which keeps at most one primary
 * contact (setting a new primary demotes the previous one).
 */
@Entity
@Table(name = "partner_contact")
@EntityListeners(AuditingEntityListener.class)
public class PartnerContact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "partner_id", nullable = false)
    private Partner partner;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(length = 64)
    private String position;

    @Column(length = 32)
    private String phone;

    @Column(length = 128)
    private String email;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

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

    protected PartnerContact() {
    }

    PartnerContact(Partner partner, String name, String position, String phone, String email, boolean primary) {
        this.partner = partner;
        this.name = Partner.requireText(name, "contact name");
        this.position = position;
        this.phone = phone;
        this.email = email;
        this.primary = primary;
    }

    void changeDetails(String name, String position, String phone, String email, boolean primary) {
        this.name = Partner.requireText(name, "contact name");
        this.position = Partner.blankToNull(position);
        this.phone = Partner.blankToNull(phone);
        this.email = Partner.blankToNull(email);
        this.primary = primary;
    }

    void demote() {
        this.primary = false;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPosition() {
        return position;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public boolean isPrimary() {
        return primary;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
