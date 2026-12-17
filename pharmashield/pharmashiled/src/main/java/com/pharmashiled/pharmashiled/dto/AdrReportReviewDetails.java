package com.pharmashiled.pharmashiled.dto;

import com.pharmashiled.pharmashiled.entity.AdrReportReview;
import com.pharmashiled.pharmashiled.enums.ReviewStatus;

import java.time.LocalDateTime;

public record AdrReportReviewDetails(
        String reviewId,
        String reviewerId,
        String reviewerName,
        String clinicalFindings,
        String symptomAssessment,
        String reviewComments,
        String recommendations,
        ReviewStatus finalDecision,
        LocalDateTime reviewedAt
) {
    public static AdrReportReviewDetails from(AdrReportReview review) {
        return new AdrReportReviewDetails(review.getId(), review.getReviewer().getId(),
                review.getReviewerName(), review.getClinicalFindings(), review.getSymptomAssessment(),
                review.getReviewComments(), review.getRecommendations(), review.getFinalDecision(),
                review.getReviewedAt());
    }
}
