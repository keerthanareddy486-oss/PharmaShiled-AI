package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrReportRequest;
import com.pharmashiled.pharmashiled.dto.AdrReportResponse;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse;
import com.pharmashiled.pharmashiled.dto.AdrReportReviewDetails;
import com.pharmashiled.pharmashiled.dto.AdrReviewRequest;
import com.pharmashiled.pharmashiled.entity.AdrReport;
import com.pharmashiled.pharmashiled.entity.AdrReportReview;
import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import com.pharmashiled.pharmashiled.repository.AdrReportRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportReviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
public class AdrReportService {

    private final AdrReportRepository adrReportRepository;
    private final AdrAnalysisService adrAnalysisService;
    private final AdrReportReviewRepository reviewRepository;

    public AdrReportService(AdrReportRepository adrReportRepository, AdrAnalysisService adrAnalysisService,
                            AdrReportReviewRepository reviewRepository) {
        this.adrReportRepository = adrReportRepository;
        this.adrAnalysisService = adrAnalysisService;
        this.reviewRepository = reviewRepository;
    }

    @Transactional
    public AdrReportResponse createReport(AdrReportRequest request, AppUser owner) {
        String id;
        do {
            id = UUID.randomUUID().toString();
        } while (adrReportRepository.existsById(id));

        AdrAnalysisResponse analysis = adrAnalysisService.analyze(new AdrAnalysisRequest(
                request.medicineName(), request.dosage(), request.reportedSymptoms(), request.description()));
        AdrReport report = new AdrReport(
                id,
                request.patientAge(),
                request.gender(),
                request.medicineName(),
                request.dosage(),
                request.reactionDate(),
                request.reportedSymptoms(),
                request.description(),
                ReviewStatus.PENDING,
                null,
                owner
        );
        report.recordAnalysisSnapshot(analysis);
        return toResponse(adrReportRepository.saveAndFlush(report));
    }

    @Transactional(readOnly = true)
    public List<AdrReportResponse> getReports(String ownerId, boolean canViewAll) {
        return getReports(ownerId, canViewAll, null);
    }

    @Transactional(readOnly = true)
    public List<AdrReportResponse> getReports(String ownerId, boolean canViewAll, ReviewStatus status) {
        List<AdrReport> reports = canViewAll
                ? status == null ? adrReportRepository.findAllByOrderByCreatedAtDesc()
                    : adrReportRepository.findAllByReviewStatusOrderByCreatedAtDesc(status)
                : status == null ? adrReportRepository.findAllByOwner_IdOrderByCreatedAtDesc(ownerId)
                    : adrReportRepository.findAllByOwner_IdAndReviewStatusOrderByCreatedAtDesc(ownerId, status);
        return reports.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdrReportResponse getReportById(String id, String ownerId, boolean canViewAll) {
        return (canViewAll
                ? adrReportRepository.findById(id)
                : adrReportRepository.findByIdAndOwner_Id(id, ownerId))
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ADR report not found."));
    }

    @Transactional
    public AdrReportResponse updateReview(String id, ReviewStatus status, String reviewerNotes) {
        AdrReport report = adrReportRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "ADR report not found for ID: " + id
                ));
        if (report.getReviewStatus() != ReviewStatus.PENDING || status != ReviewStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A finalized review cannot be changed from " + report.getReviewStatus() + " to " + status
            );
        }
        report.updateReview(status, reviewerNotes);
        return toResponse(adrReportRepository.save(report));
    }

    @Transactional
    public AdrReportResponse submitReview(String id, AdrReviewRequest request, AppUser reviewer) {
        if (request.status() != ReviewStatus.APPROVED && request.status() != ReviewStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A final review decision must be APPROVED or REJECTED.");
        }
        AdrReport report = adrReportRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ADR report not found for ID: " + id));
        if (report.getReviewStatus() != ReviewStatus.PENDING || reviewRepository.existsByReport_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A finalized review cannot be changed; this report already has a saved review.");
        }

        String findings = requiredText(request.clinicalFindings(), "Clinical review findings");
        String assessment = requiredText(request.symptomAssessment(), "Symptom assessment");
        String comments = firstText(request.reviewComments(), request.reviewerNotes());
        comments = requiredText(comments, "Review comments");
        String recommendations = requiredText(request.recommendations(), "Recommendations");

        AdrReportReview review = new AdrReportReview(report, reviewer, reviewer.getFullName(), findings, assessment,
                comments, recommendations, request.status(), LocalDateTime.now(ZoneOffset.UTC));
        reviewRepository.saveAndFlush(review);
        report.updateReview(request.status(), comments);
        adrReportRepository.saveAndFlush(report);
        return toResponse(report);
    }

    private AdrReportResponse toResponse(AdrReport report) {
        AdrAnalysisResponse analysis = adrAnalysisService.analyzeWithoutMl(new AdrAnalysisRequest(
                report.getMedicineName(),
                report.getDosage(),
                report.getReportedSymptoms(),
                report.getDescription()
        ));
        return new AdrReportResponse(
                report.getId(),
                report.getPatientAge(),
                report.getGender(),
                report.getMedicineName(),
                report.getDosage(),
                report.getReactionDate(),
                report.getReportedSymptoms(),
                report.getDescription(),
                report.getReviewStatus(),
                report.getReviewerNotes(),
                analysis.priority(),
                analysis.extractedSymptoms(),
                analysis.matchedWarningKeywords(),
                report.getCreatedAt(),
                report.getMlPredictedCategory() != null,
                report.getMlModelPrediction(),
                report.getMlPredictedCategory(),
                report.getMlRequiresHumanReview(),
                reviewRepository.findByReport_Id(report.getId()).map(AdrReportReviewDetails::from).orElse(null)
        );
    }

    private static String requiredText(String value, String label) {
        if (value != null && !value.isBlank()) return value.trim();
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is required.");
    }

    private static String firstText(String first, String second) {
        if (first != null && !first.isBlank()) return first.trim();
        return second == null ? null : second.trim();
    }
}
