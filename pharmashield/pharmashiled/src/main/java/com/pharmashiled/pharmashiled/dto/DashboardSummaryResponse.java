package com.pharmashiled.pharmashiled.dto;

import java.util.List;

public record DashboardSummaryResponse(
        int totalReports,
        int highPriority,
        int mediumPriority,
        int lowPriority,
        int pendingReview,
        int approvedReview,
        int rejectedReview,
        List<SymptomCountResponse> topSymptoms,
        List<MedicineCountResponse> topMedicines,
        String dataNote
) {
}
