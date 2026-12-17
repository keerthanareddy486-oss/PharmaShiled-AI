-- Additive migration for role-based professional verification.
-- Run against pharmashield_ai before starting the updated Spring Boot backend.
-- Existing app_users rows are preserved and default to ACTIVE.
ALTER TABLE app_users
    ADD COLUMN account_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE';

-- Preserve the current values and add the verified professional roles used by AppRole.
ALTER TABLE app_users
    MODIFY COLUMN role ENUM('ADMIN', 'MEDICAL_REVIEWER', 'USER', 'MEDICAL_EXPERT', 'RESEARCHER') NOT NULL;

CREATE TABLE expert_verification_applications (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    requested_role VARCHAR(32) NOT NULL,
    designation VARCHAR(120) NOT NULL,
    institution VARCHAR(180) NOT NULL,
    qualification_details VARCHAR(1000) NOT NULL,
    consent_at DATETIME NOT NULL,
    status VARCHAR(24) NOT NULL,
    rejection_reason VARCHAR(1000) NULL,
    reviewed_by VARCHAR(36) NULL,
    reviewed_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_expert_verification_user UNIQUE (user_id),
    CONSTRAINT fk_expert_verification_user FOREIGN KEY (user_id) REFERENCES app_users(id),
    INDEX ix_expert_verification_status_created (status, created_at)
);

CREATE TABLE expert_verification_documents (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    application_id VARCHAR(36) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(80) NOT NULL,
    size_bytes BIGINT NOT NULL,
    storage_key VARCHAR(80) NOT NULL,
    CONSTRAINT uk_expert_verification_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_expert_document_application FOREIGN KEY (application_id) REFERENCES expert_verification_applications(id),
    INDEX ix_expert_document_application (application_id)
);
