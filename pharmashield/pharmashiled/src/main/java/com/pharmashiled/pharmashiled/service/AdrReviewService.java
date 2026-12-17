package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrReportResponse;
import com.pharmashiled.pharmashiled.dto.AdrReviewRequest;
import com.pharmashiled.pharmashiled.dto.AdrReviewResponse;
import com.pharmashiled.pharmashiled.entity.AppUser;
import org.springframework.stereotype.Service;

@Service
public class AdrReviewService {

    private static final String REVIEW_MESSAGE =
            "Demonstration review status only. This does not establish medical causation or clinical validation.";

    private final AdrReportService adrReportService;

    public AdrReviewService(AdrReportService adrReportService) {
        this.adrReportService = adrReportService;
    }

    public AdrReviewResponse reviewReport(String reportId, AdrReviewRequest request, AppUser reviewer) {
        AdrReportResponse updatedReport = request.status() == com.pharmashiled.pharmashiled.enums.ReviewStatus.PENDING
                ? adrReportService.updateReview(reportId, request.status(), request.reviewerNotes())
                : adrReportService.submitReview(reportId, request, reviewer);
        return new AdrReviewResponse(
                updatedReport.id(),
                updatedReport.reviewStatus(),
                updatedReport.reviewerNotes(),
                REVIEW_MESSAGE,
                updatedReport.review()
        );
    }
}
