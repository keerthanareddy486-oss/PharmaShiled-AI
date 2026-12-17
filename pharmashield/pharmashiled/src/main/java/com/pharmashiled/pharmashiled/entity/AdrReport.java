package com.pharmashiled.pharmashiled.entity;

import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "adr_reports")
public class AdrReport {

    @Id
    @Column(nullable = false, updatable = false, length = 36)
    private String id;

    @Column(name = "patient_age", nullable = false)
    private Integer patientAge;

    @Column(nullable = false, length = 100)
    private String gender;

    @Column(name = "medicine_name", nullable = false, length = 255)
    private String medicineName;

    @Column(nullable = false, length = 100)
    private String dosage;

    @Column(name = "reaction_date", nullable = false)
    private LocalDate reactionDate;

    @Column(name = "reported_symptoms", nullable = false, columnDefinition = "TEXT")
    private String reportedSymptoms;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 16)
    private ReviewStatus reviewStatus;

    @Column(name = "reviewer_notes", columnDefinition = "TEXT")
    private String reviewerNotes;

    @Column(name = "ml_model_prediction", length = 32)
    private String mlModelPrediction;

    @Column(name = "ml_predicted_category", length = 32)
    private String mlPredictedCategory;

    @Column(name = "ml_requires_human_review")
    private Boolean mlRequiresHumanReview;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;

    protected AdrReport() {
    }

    public AdrReport(
            String id,
            Integer patientAge,
            String gender,
            String medicineName,
            String dosage,
            LocalDate reactionDate,
            String reportedSymptoms,
            String description,
            ReviewStatus reviewStatus,
            String reviewerNotes
    ) {
        this.id = id;
        this.patientAge = patientAge;
        this.gender = gender;
        this.medicineName = medicineName;
        this.dosage = dosage;
        this.reactionDate = reactionDate;
        this.reportedSymptoms = reportedSymptoms;
        this.description = description;
        this.reviewStatus = reviewStatus;
        this.reviewerNotes = reviewerNotes;
    }

    public AdrReport(
            String id,
            Integer patientAge,
            String gender,
            String medicineName,
            String dosage,
            LocalDate reactionDate,
            String reportedSymptoms,
            String description,
            ReviewStatus reviewStatus,
            String reviewerNotes,
            AppUser owner
    ) {
        this(id, patientAge, gender, medicineName, dosage, reactionDate, reportedSymptoms, description,
                reviewStatus, reviewerNotes);
        this.owner = owner;
    }

    @PrePersist
    void setDefaultsBeforePersist() {
        if (reviewStatus == null) {
            reviewStatus = ReviewStatus.PENDING;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now(Clock.systemUTC());
        }
    }

    public void updateReview(ReviewStatus status, String notes) {
        reviewStatus = status;
        reviewerNotes = notes;
    }

    public void recordAnalysisSnapshot(AdrAnalysisResponse analysis) {
        mlModelPrediction = analysis.mlPrediction();
        mlPredictedCategory = analysis.predictedCategory();
        mlRequiresHumanReview = analysis.mlAvailable() ? analysis.requiresHumanReview() : null;
    }

    public String getId() {
        return id;
    }

    public Integer getPatientAge() {
        return patientAge;
    }

    public String getGender() {
        return gender;
    }

    public String getMedicineName() {
        return medicineName;
    }

    public String getDosage() {
        return dosage;
    }

    public LocalDate getReactionDate() {
        return reactionDate;
    }

    public String getReportedSymptoms() {
        return reportedSymptoms;
    }

    public String getDescription() {
        return description;
    }

    public ReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getReviewerNotes() {
        return reviewerNotes;
    }

    public String getMlModelPrediction() { return mlModelPrediction; }
    public String getMlPredictedCategory() { return mlPredictedCategory; }
    public Boolean getMlRequiresHumanReview() { return mlRequiresHumanReview; }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public AppUser getOwner() {
        return owner;
    }
}
