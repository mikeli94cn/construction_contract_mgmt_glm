-- V2 — project module (docs/ARCHITECTURE.md §4 V2)
-- Notes:
--  * Status / role columns follow ADR-0002 (VARCHAR + CHECK instead of MySQL ENUM).
--  * Currency codes are VARCHAR(3) so that Hibernate schema validation matches the
--    shared Money embeddable (amount + currency_code).
--  * organization_id and user_id reference identity tables by id only (no JPA
--    association across module boundaries).

-- ---------------------------------------------------------------------------
-- project
-- ---------------------------------------------------------------------------
CREATE TABLE project (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    organization_id  BIGINT UNSIGNED NOT NULL,
    code             VARCHAR(32)     NOT NULL,
    name             VARCHAR(128)    NOT NULL,
    owner            VARCHAR(128)    NULL COMMENT 'Project owner: the client / employer commissioning the works',
    location         VARCHAR(255)    NULL,
    start_date       DATE            NULL,
    planned_end_date DATE            NULL,
    status           VARCHAR(16)     NOT NULL,
    budget           DECIMAL(18,2)   NULL,
    budget_currency  VARCHAR(3)      NULL,
    description      VARCHAR(1000)   NULL,
    version          BIGINT          NOT NULL DEFAULT 0,
    created_by       VARCHAR(64)     NULL,
    created_at       DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by       VARCHAR(64)     NULL,
    updated_at       DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_project_org_code UNIQUE (organization_id, code),
    CONSTRAINT fk_project_organization FOREIGN KEY (organization_id) REFERENCES organization (id),
    INDEX idx_project_status (status),
    CONSTRAINT ck_project_status CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_project_budget CHECK (budget IS NULL OR budget >= 0),
    CONSTRAINT ck_project_budget_currency CHECK (budget IS NULL OR budget_currency IS NOT NULL),
    CONSTRAINT ck_project_dates
        CHECK (start_date IS NULL OR planned_end_date IS NULL OR planned_end_date >= start_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------------------
-- project_member (part of the project aggregate)
-- ---------------------------------------------------------------------------
CREATE TABLE project_member (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    project_id    BIGINT UNSIGNED NOT NULL,
    user_id       BIGINT UNSIGNED NOT NULL,
    project_role  VARCHAR(16)     NOT NULL,
    created_by    VARCHAR(64)     NULL,
    created_at    DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by    VARCHAR(64)     NULL,
    updated_at    DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_project_member UNIQUE (project_id, user_id),
    CONSTRAINT fk_project_member_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_project_member_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    INDEX idx_project_member_user (user_id),
    CONSTRAINT ck_project_member_role CHECK (project_role IN ('MANAGER', 'ENGINEER', 'FINANCE', 'VIEWER'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
