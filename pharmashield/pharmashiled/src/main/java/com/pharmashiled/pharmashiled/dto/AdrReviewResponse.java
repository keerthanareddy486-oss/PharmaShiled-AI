package com.pharmashiled.pharmashiled.dto;

import com.pharmashiled.pharmashiled.enums.ReviewStatus;

public record AdrReviewResponse(
        String reportId,
        ReviewStatus status,
        String reviewerNotes,
        String message,
        AdrReportReviewDetails review
) {
    public AdrReviewResponse(String reportId, ReviewStatus status, String reviewerNotes, String message) {
        this(reportId, status, reviewerNotes, message, null);
    }
}
