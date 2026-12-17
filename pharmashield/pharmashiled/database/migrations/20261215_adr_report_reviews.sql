-- Additive ADR review workflow migration.
-- Adds immutable, one-review-per-report audit records and report-time ML snapshots.
ALTER TABLE adr_reports
    ADD COLUMN ml_model_prediction VARCHAR(32) NULL,
    ADD COLUMN ml_predicted_category VARCHAR(32) NULL,
    ADD COLUMN ml_requires_human_review BOOLEAN NULL;

CREATE TABLE adr_report_reviews (
    id VARCHAR(36) NOT NULL,
    report_id VARCHAR(36) NOT NULL,
    reviewer_id VARCHAR(36) NOT NULL,
    reviewer_name VARCHAR(100) NOT NULL,
    clinical_findings TEXT NOT NULL,
    symptom_assessment TEXT NOT NULL,
    review_comments TEXT NOT NULL,
    recommendations TEXT NOT NULL,
    final_decision ENUM('APPROVED', 'REJECTED') NOT NULL,
    reviewed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_adr_report_review_report UNIQUE (report_id),
    CONSTRAINT fk_adr_report_review_report FOREIGN KEY (report_id) REFERENCES adr_reports(id),
    CONSTRAINT fk_adr_report_review_reviewer FOREIGN KEY (reviewer_id) REFERENCES app_users(id),
    INDEX ix_adr_report_review_reviewer_date (reviewer_id, reviewed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
