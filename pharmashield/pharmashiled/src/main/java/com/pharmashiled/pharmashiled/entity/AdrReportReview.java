package com.pharmashiled.pharmashiled.entity;

import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "adr_report_reviews", uniqueConstraints =
        @UniqueConstraint(name = "uk_adr_report_review_report", columnNames = "report_id"))
public class AdrReportReview {
    @Id
    @Column(nullable = false, updatable = false, length = 36)
    private String id = UUID.randomUUID().toString();

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, unique = true)
    private AdrReport report;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private AppUser reviewer;

    @Column(name = "reviewer_name", nullable = false, length = 100)
    private String reviewerName;

    @Column(name = "clinical_findings", nullable = false, columnDefinition = "TEXT")
    private String clinicalFindings;

    @Column(name = "symptom_assessment", nullable = false, columnDefinition = "TEXT")
    private String symptomAssessment;

    @Column(name = "review_comments", nullable = false, columnDefinition = "TEXT")
    private String reviewComments;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String recommendations;

    @Enumerated(EnumType.STRING)
    @Column(name = "final_decision", nullable = false, length = 16)
    private ReviewStatus finalDecision;

    @Column(name = "reviewed_at", nullable = false)
    private LocalDateTime reviewedAt;

    protected AdrReportReview() { }

    public AdrReportReview(AdrReport report, AppUser reviewer, String reviewerName,
                           String clinicalFindings, String symptomAssessment, String reviewComments,
                           String recommendations, ReviewStatus finalDecision, LocalDateTime reviewedAt) {
        this.report = report;
        this.reviewer = reviewer;
        this.reviewerName = reviewerName;
        this.clinicalFindings = clinicalFindings;
        this.symptomAssessment = symptomAssessment;
        this.reviewComments = reviewComments;
        this.recommendations = recommendations;
        this.finalDecision = finalDecision;
        this.reviewedAt = reviewedAt;
    }

    public String getId() { return id; }
    public AdrReport getReport() { return report; }
    public AppUser getReviewer() { return reviewer; }
    public String getReviewerName() { return reviewerName; }
    public String getClinicalFindings() { return clinicalFindings; }
    public String getSymptomAssessment() { return symptomAssessment; }
    public String getReviewComments() { return reviewComments; }
    public String getRecommendations() { return recommendations; }
    public ReviewStatus getFinalDecision() { return finalDecision; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
}
