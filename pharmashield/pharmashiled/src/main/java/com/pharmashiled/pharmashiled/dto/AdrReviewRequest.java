package com.pharmashiled.pharmashiled.dto;

import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdrReviewRequest(
        @NotNull ReviewStatus status,
        @Size(max = 1000) String reviewerNotes,
        @Size(max = 8000) String clinicalFindings,
        @Size(max = 8000) String symptomAssessment,
        @Size(max = 8000) String reviewComments,
        @Size(max = 8000) String recommendations
) {
    public AdrReviewRequest(ReviewStatus status, String reviewerNotes) {
        this(status, reviewerNotes, null, null, null, null);
    }
}
