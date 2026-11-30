-- V1 — identity module (docs/ARCHITECTURE.md §4 V1)
-- Notes:
--  * Status columns use VARCHAR + CHECK constraints (instead of MySQL ENUM) so that
--    Hibernate schema validation and future value additions stay simple. See ADR-0002.
--  * ${admin_password_hash} is a Flyway placeholder resolved from the CCM_ADMIN_PASSWORD_HASH
--    environment variable. Never commit a production password here.

-- ---------------------------------------------------------------------------
-- organization
-- ---------------------------------------------------------------------------
CREATE TABLE organization (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    code          VARCHAR(32)     NOT NULL,
    name          VARCHAR(128)    NOT NULL,
    status        VARCHAR(16)     NOT NULL,
    version       BIGINT          NOT NULL DEFAULT 0,
    created_by    VARCHAR(64)     NULL,
    created_at    DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by    VARCHAR(64)     NULL,
    updated_at    DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_organization_code UNIQUE (code),
    CONSTRAINT ck_organization_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------------------
-- role (seeded with the platform roles)
-- ---------------------------------------------------------------------------
CREATE TABLE role (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    code          VARCHAR(32)     NOT NULL,
    name          VARCHAR(64)     NOT NULL,
    description   VARCHAR(255)    NULL,
    created_by    VARCHAR(64)     NULL,
    created_at    DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by    VARCHAR(64)     NULL,
    updated_at    DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_role_code UNIQUE (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------------------
-- app_user
-- ---------------------------------------------------------------------------
CREATE TABLE app_user (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username         VARCHAR(64)     NOT NULL,
    password_hash    VARCHAR(72)     NOT NULL,
    full_name        VARCHAR(128)    NOT NULL,
    email            VARCHAR(128)    NULL,
    phone            VARCHAR(32)     NULL,
    status           VARCHAR(16)     NOT NULL,
    organization_id  BIGINT UNSIGNED NOT NULL,
    version          BIGINT          NOT NULL DEFAULT 0,
    created_by       VARCHAR(64)     NULL,
    created_at       DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by       VARCHAR(64)     NULL,
    updated_at       DATETIME(6)     NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_app_user_username UNIQUE (username),
    CONSTRAINT fk_app_user_organization FOREIGN KEY (organization_id) REFERENCES organization (id),
    INDEX idx_app_user_organization (organization_id),
    CONSTRAINT ck_app_user_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------------------
-- user_role
-- ---------------------------------------------------------------------------
CREATE TABLE user_role (
    user_id  BIGINT UNSIGNED NOT NULL,
    role_id  BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES role (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------------------
-- seed data: default organization, platform roles, initial admin account
-- ---------------------------------------------------------------------------
INSERT INTO organization (code, name, status, created_by)
VALUES ('HQ', 'Headquarters', 'ACTIVE', 'system');

INSERT INTO role (code, name, description, created_by) VALUES
    ('ADMIN',            'Administrator',      'Full system administration',           'system'),
    ('CONTRACT_MANAGER', 'Contract Manager',   'Manages contracts and their lifecycle', 'system'),
    ('FINANCE',          'Finance',            'Confirms and records payments',         'system'),
    ('APPROVER',         'Approver',           'Decides approval workflow tasks',       'system'),
    ('VIEWER',           'Viewer',             'Read-only access',                      'system');

INSERT INTO app_user (username, password_hash, full_name, status, organization_id, created_by)
VALUES ('admin', '${admin_password_hash}', 'System Administrator', 'ACTIVE', 1, 'system');

INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM app_user u, role r
WHERE u.username = 'admin' AND r.code = 'ADMIN';
