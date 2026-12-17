package com.pharmashiled.pharmashiled.dto;

import com.pharmashiled.pharmashiled.enums.ReviewStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record AdrReportResponse(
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
        AdrAnalysisResponse.Priority priority,
        List<String> extractedSymptoms,
        List<String> matchedWarningKeywords,
        LocalDateTime createdAt,
        boolean mlAvailable,
        String mlModelPrediction,
        String mlPredictedCategory,
        Boolean mlRequiresHumanReview,
        AdrReportReviewDetails review
) {
    public AdrReportResponse(String id, Integer patientAge, String gender, String medicineName, String dosage,
                             LocalDate reactionDate, String reportedSymptoms, String description,
                             ReviewStatus reviewStatus, String reviewerNotes,
                             AdrAnalysisResponse.Priority priority, List<String> extractedSymptoms,
                             List<String> matchedWarningKeywords) {
        this(id, patientAge, gender, medicineName, dosage, reactionDate, reportedSymptoms, description,
                reviewStatus, reviewerNotes, priority, extractedSymptoms, matchedWarningKeywords,
                null, false, null, null, null, null);
    }

    public AdrReportResponse withReview(ReviewStatus status, String notes) {
        return new AdrReportResponse(
                id,
                patientAge,
                gender,
                medicineName,
                dosage,
                reactionDate,
                reportedSymptoms,
                description,
                status,
                notes,
                priority,
                extractedSymptoms,
                matchedWarningKeywords,
                createdAt,
                mlAvailable,
                mlModelPrediction,
                mlPredictedCategory,
                mlRequiresHumanReview,
                review
        );
    }
}
