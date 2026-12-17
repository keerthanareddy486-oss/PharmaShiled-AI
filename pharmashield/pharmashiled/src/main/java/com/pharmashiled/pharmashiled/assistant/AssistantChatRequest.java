package com.pharmashiled.pharmashiled.assistant;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;


import java.util.List;

public record AssistantChatRequest(
        @NotNull AssistantIntent intent,
        @NotBlank @Size(max = 2000) String message,
        @Size(max = 255) String medicineName,
        @Valid AdrAnalysisRequest analysisRequest,
        @Size(max = 8) List<@Valid AssistantTurn> history,
        boolean allowExternalProcessing
) {
}
