package com.pharmashiled.pharmashiled.dto;

import java.util.List;
import java.util.Map;

public record AdrAnalysisResponse(
        String medicineName,
        List<String> identifiedMedicineNames,
        String reportedSymptoms,
        List<String> extractedSymptoms,
        List<String> matchedKeywords,
        List<String> matchedWarningKeywords,
        Priority priority,
        String explanation,
        boolean requiresHumanReview,
        String disclaimer,
        boolean mlAvailable,
        String mlPrediction,
        String predictedCategory,
        String ruleBasedSafetyFlag,
        Map<String, Double> modelProbabilities,
        List<String> matchedSeverePhrases
) {
    public AdrAnalysisResponse(
            String medicineName,
            List<String> identifiedMedicineNames,
            String reportedSymptoms,
            List<String> extractedSymptoms,
            List<String> matchedKeywords,
            List<String> matchedWarningKeywords,
            Priority priority,
            String explanation,
            boolean requiresHumanReview,
            String disclaimer
    ) {
        this(
                medicineName,
                identifiedMedicineNames,
                reportedSymptoms,
                extractedSymptoms,
                matchedKeywords,
                matchedWarningKeywords,
                priority,
                explanation,
                requiresHumanReview,
                disclaimer,
                false,
                null,
                null,
                null,
                Map.of(),
                List.of()
        );
    }

    public enum Priority {
        LOW,
        MEDIUM,
        HIGH
    }
}
