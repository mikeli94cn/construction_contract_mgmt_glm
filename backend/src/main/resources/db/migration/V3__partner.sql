-- V3 — partner module (docs/ARCHITECTURE.md §4 V3)
-- Notes:
--  * Status / type columns follow ADR-0002 (VARCHAR + CHECK instead of MySQL ENUM).
--  * organization_id references the identity table by id only (ADR-0005).

-- ---------------------------------------------------------------------------
-- business_partner
-- ---------------------------------------------------------------------------
CREATE TABLE business_partner (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    organization_id BIGINT UNSIGNED NOT NULL,
    code            VARCHAR(32)     NOT NULL,
    name            VARCHAR(128)    NOT NULL,
    partner_type    VARCHAR(16)     NOT NULL,
    tax_no          VARCHAR(32)     NULL,
    legal_rep       VARCHAR(64)     NULL,
    contact_phone   VARCHAR(32)     NULL,
    address         VARCHAR(255)    NULL,
    bank_name       VARCHAR(128)    NULL,
    bank_account    VARCHAR(64)     NULL,
    status          VARCHAR(16)     NOT NULL,
    version         BIGINT          NOT NULL DEFAULT 0,
    created_by      VARCHAR(64)     NULL,
    created_at      DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by      VARCHAR(64)     NULL,
    updated_at      DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_business_partner_org_code UNIQUE (organization_id, code),
    CONSTRAINT fk_business_partner_organization FOREIGN KEY (organization_id) REFERENCES organization (id),
    INDEX idx_business_partner_status (status),
    INDEX idx_business_partner_type (partner_type),
    CONSTRAINT ck_business_partner_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'BLACKLISTED')),
    CONSTRAINT ck_business_partner_type
        CHECK (partner_type IN ('SUPPLIER', 'SUBCONTRACTOR', 'CONSULTANT', 'OWNER', 'OTHER'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------------------
-- partner_contact (part of the partner aggregate)
-- ---------------------------------------------------------------------------
CREATE TABLE partner_contact (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    partner_id  BIGINT UNSIGNED NOT NULL,
    name        VARCHAR(128)    NOT NULL,
    position    VARCHAR(64)     NULL,
    phone       VARCHAR(32)     NULL,
    email       VARCHAR(128)    NULL,
    is_primary  TINYINT(1)      NOT NULL DEFAULT 0,
    created_by  VARCHAR(64)     NULL,
    created_at  DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by  VARCHAR(64)     NULL,
    updated_at  DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_partner_contact_partner FOREIGN KEY (partner_id) REFERENCES business_partner (id),
    INDEX idx_partner_contact_partner (partner_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
