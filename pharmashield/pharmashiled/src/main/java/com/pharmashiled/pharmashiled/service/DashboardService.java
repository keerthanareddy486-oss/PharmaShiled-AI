package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrReportResponse;
import com.pharmashiled.pharmashiled.dto.DashboardSummaryResponse;
import com.pharmashiled.pharmashiled.dto.MedicineCountResponse;
import com.pharmashiled.pharmashiled.dto.SymptomCountResponse;
import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class DashboardService {

    private final AdrReportService adrReportService;

    public DashboardService(AdrReportService adrReportService) {
        this.adrReportService = adrReportService;
    }

    public DashboardSummaryResponse getSummary(String ownerId, boolean canViewAll) {
        List<AdrReportResponse> reports = adrReportService.getReports(ownerId, canViewAll);
        Map<ReviewStatus, Integer> reviewCounts = new EnumMap<>(ReviewStatus.class);
        Map<String, Integer> priorityCounts = new HashMap<>();
        for (String priority : List.of("HIGH", "MEDIUM", "LOW")) {
            priorityCounts.put(priority, 0);
        }
        for (ReviewStatus status : ReviewStatus.values()) {
            reviewCounts.put(status, 0);
        }

        Map<String, Count> symptomCounts = new HashMap<>();
        Map<String, Count> medicineCounts = new HashMap<>();
        int reportsWithoutPriority = 0;
        int reportsWithoutReviewStatus = 0;

        for (AdrReportResponse report : reports) {
            if (report.reviewStatus() == null) {
                reportsWithoutReviewStatus++;
            } else {
                reviewCounts.merge(report.reviewStatus(), 1, Integer::sum);
            }

            addCount(medicineCounts, report.medicineName());
            if (report.priority() == null) {
                reportsWithoutPriority++;
                continue;
            }

            priorityCounts.merge(report.priority().name(), 1, Integer::sum);

            Set<String> symptomsInReport = new HashSet<>();
            for (String symptom : report.extractedSymptoms()) {
                if (!hasText(symptom)) {
                    continue;
                }
                String key = normalize(symptom);
                if (symptomsInReport.add(key)) {
                    addCount(symptomCounts, symptom);
                }
            }
        }

        String dataNote = "Priority and symptom counts use the current Java demo rules; no ML requests are made for dashboard summaries; any ML output shown on a report is the experimental inference snapshot captured at submission. "
                + reportsWithoutPriority
                + " report(s) without a calculated priority were excluded from priority and symptom counts; "
                + reportsWithoutReviewStatus
                + " report(s) without review status were excluded from review counts.";

        return new DashboardSummaryResponse(
                reports.size(),
                priorityCounts.get("HIGH"),
                priorityCounts.get("MEDIUM"),
                priorityCounts.get("LOW"),
                reviewCounts.get(ReviewStatus.PENDING),
                reviewCounts.get(ReviewStatus.APPROVED),
                reviewCounts.get(ReviewStatus.REJECTED),
                toSymptomCounts(symptomCounts),
                toMedicineCounts(medicineCounts),
                dataNote
        );
    }

    private static void addCount(Map<String, Count> counts, String label) {
        if (!hasText(label)) {
            return;
        }
        String displayLabel = label.trim();
        counts.compute(normalize(displayLabel), (key, current) ->
                current == null ? new Count(displayLabel, 1) : new Count(current.label(), current.count() + 1));
    }

    private static List<SymptomCountResponse> toSymptomCounts(Map<String, Count> counts) {
        return counts.values().stream()
                .sorted(COUNT_ORDER)
                .map(count -> new SymptomCountResponse(count.label(), count.count()))
                .toList();
    }

    private static List<MedicineCountResponse> toMedicineCounts(Map<String, Count> counts) {
        return counts.values().stream()
                .sorted(COUNT_ORDER)
                .map(count -> new MedicineCountResponse(count.label(), count.count()))
                .toList();
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static final Comparator<Count> COUNT_ORDER = Comparator
            .comparingInt(Count::count)
            .reversed()
            .thenComparing(Count::label, String.CASE_INSENSITIVE_ORDER);

    private record Count(String label, int count) {
    }
}
