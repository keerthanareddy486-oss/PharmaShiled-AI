package com.pharmashiled.pharmashiled.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

public record AdrMlPredictionResponse(
        @JsonProperty("medicine_name") String medicineName,
        @JsonProperty("reported_symptoms") String reportedSymptoms,
        @JsonProperty("model_prediction") String modelPrediction,
        @JsonProperty("predicted_category") String predictedCategory,
        @JsonProperty("model_probabilities") Map<String, Double> modelProbabilities,
        @JsonProperty("rule_based_safety_flag") String ruleBasedSafetyFlag,
        @JsonProperty("matched_severe_phrases") List<String> matchedSeverePhrases,
        @JsonProperty("requires_human_review") boolean requiresHumanReview,
        @JsonProperty("explanation") String explanation
) {
}
