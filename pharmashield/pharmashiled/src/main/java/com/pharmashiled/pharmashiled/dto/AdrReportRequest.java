package com.pharmashiled.pharmashiled.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record AdrReportRequest(
        @NotNull @Min(1) @Max(120) Integer patientAge,
        @NotBlank String gender,
        @NotBlank String medicineName,
        @NotBlank String dosage,
        @NotNull LocalDate reactionDate,
        @NotBlank String reportedSymptoms,
        String description
) {
}
