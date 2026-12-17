package com.pharmashiled.pharmashiled.dto;

import jakarta.validation.constraints.NotBlank;

public record AdrAnalysisRequest(
        @NotBlank String medicineName,
        String dosage,
        @NotBlank String reportedSymptoms,
        String description
) {
}
