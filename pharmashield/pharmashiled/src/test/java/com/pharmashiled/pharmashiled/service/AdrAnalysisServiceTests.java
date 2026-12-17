package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse;
import com.pharmashiled.pharmashiled.dto.AdrMlPredictionResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdrAnalysisServiceTests {

    private static final String SEVERE_PHRASES =
            "anaphylaxis,difficulty breathing,difficulty in breathing,breathing difficulty,"
                    + "shortness of breath,trouble breathing,unable to breathe,cannot breathe,"
                    + "hospitalization,hospitalized";

    @Test
    void preservesMlCategoriesAndKeepsJavaSeverePriorityIndependentOfMl() {
        AdrMlClientService mlClient = new AdrMlClientService("http://127.0.0.1:8000", 50, 50) {
            @Override
            public AdrMlPredictionResponse predict(AdrAnalysisRequest request) {
                return new AdrMlPredictionResponse(
                        request.medicineName(),
                        request.reportedSymptoms(),
                        "ROUTINE_REVIEW",
                        "REVIEW_REQUIRED",
                        Map.of("ROUTINE_REVIEW", 0.9, "REVIEW_REQUIRED", 0.1),
                        "SEVERE_WARNING_MATCHED",
                        List.of("difficulty in breathing"),
                        true,
                        "Synthetic test response."
                );
            }
        };
        TriageService triageService = new TriageService(SEVERE_PHRASES);
        AdrAnalysisService analysisService = new AdrAnalysisService(
                "DemoMedicine",
                "headache," + SEVERE_PHRASES,
                triageService,
                mlClient
        );

        AdrAnalysisResponse response = analysisService.analyze(new AdrAnalysisRequest(
                "DemoMedicine",
                "250 mg",
                "Difficulty in breathing",
                "Synthetic demonstration test."
        ));

        assertEquals(AdrAnalysisResponse.Priority.HIGH, response.priority());
        assertEquals(List.of("difficulty in breathing"), response.matchedWarningKeywords());
        assertEquals("ROUTINE_REVIEW", response.mlPrediction());
        assertEquals("REVIEW_REQUIRED", response.predictedCategory());
        assertEquals("SEVERE_WARNING_MATCHED", response.ruleBasedSafetyFlag());
    }

    @Test
    void invalidMlSafetyResponseFallsBackWithoutChangingJavaAssessment() {
        AdrMlClientService mlClient = new AdrMlClientService("http://127.0.0.1:8000", 50, 50) {
            @Override
            public AdrMlPredictionResponse predict(AdrAnalysisRequest request) {
                return new AdrMlPredictionResponse(
                        request.medicineName(),
                        request.reportedSymptoms(),
                        "ROUTINE_REVIEW",
                        "ROUTINE_REVIEW",
                        Map.of(),
                        "SEVERE_WARNING_MATCHED",
                        List.of("difficulty in breathing"),
                        false,
                        "Contradictory synthetic test response."
                );
            }
        };
        AdrAnalysisService analysisService = new AdrAnalysisService(
                "DemoMedicine",
                "headache," + SEVERE_PHRASES,
                new TriageService(SEVERE_PHRASES),
                mlClient
        );

        AdrAnalysisResponse response = analysisService.analyze(new AdrAnalysisRequest(
                "DemoMedicine",
                "250 mg",
                "Difficulty in breathing",
                "Synthetic demonstration test."
        ));

        assertEquals(AdrAnalysisResponse.Priority.HIGH, response.priority());
        assertFalse(response.mlAvailable());
        assertNull(response.mlPrediction());
        assertNull(response.predictedCategory());
        assertTrue(response.explanation().contains("unavailable or invalid"));
    }

    @Test
    void ruleOnlyAnalysisDoesNotCallMlClient() {
        AdrMlClientService mlClient = new AdrMlClientService("http://127.0.0.1:8000", 50, 50) {
            @Override
            public AdrMlPredictionResponse predict(AdrAnalysisRequest request) {
                throw new AssertionError("ML must not be called for a rule-only analysis.");
            }
        };
        AdrAnalysisService analysisService = new AdrAnalysisService(
                "DemoMedicine",
                "headache," + SEVERE_PHRASES,
                new TriageService(SEVERE_PHRASES),
                mlClient
        );

        AdrAnalysisResponse response = analysisService.analyzeWithoutMl(new AdrAnalysisRequest(
                "DemoMedicine",
                "250 mg",
                "Difficulty in breathing",
                "Synthetic demonstration test."
        ));

        assertEquals(AdrAnalysisResponse.Priority.HIGH, response.priority());
        assertFalse(response.mlAvailable());
        assertEquals(List.of("difficulty in breathing"), response.matchedWarningKeywords());
    }

    @Test
    void mlUnavailableFallbackPreservesJavaPriorityAndExplainsFallback() {
        AdrMlClientService mlClient = new AdrMlClientService("http://127.0.0.1:1", 50, 50);
        AdrAnalysisService analysisService = new AdrAnalysisService(
                "DemoMedicine",
                "headache,nausea," + SEVERE_PHRASES,
                new TriageService(SEVERE_PHRASES),
                mlClient
        );

        AdrAnalysisResponse severeResponse = analysisService.analyze(new AdrAnalysisRequest(
                "DemoMedicine",
                "250 mg",
                "Anaphylaxis",
                "Synthetic fallback test."
        ));

        assertEquals(AdrAnalysisResponse.Priority.HIGH, severeResponse.priority());
        assertFalse(severeResponse.mlAvailable());
        assertNull(severeResponse.mlPrediction());
        assertNull(severeResponse.predictedCategory());
        assertNull(severeResponse.ruleBasedSafetyFlag());
        assertTrue(severeResponse.explanation().contains("unavailable or invalid"));
    }

    @Test
    void preservesValidMlFieldsForRoutineReviewWithoutOverridingMediumJavaPriority() {
        AdrMlClientService mlClient = new AdrMlClientService("http://127.0.0.1:8000", 50, 50) {
            @Override
            public AdrMlPredictionResponse predict(AdrAnalysisRequest request) {
                return new AdrMlPredictionResponse(
                        request.medicineName(),
                        request.reportedSymptoms(),
                        "ROUTINE_REVIEW",
                        "ROUTINE_REVIEW",
                        Map.of("ROUTINE_REVIEW", 0.85, "REVIEW_REQUIRED", 0.15),
                        "NO_SEVERE_WARNING_MATCHED",
                        List.of(),
                        false,
                        "Synthetic routine test response."
                );
            }
        };
        AdrAnalysisService analysisService = new AdrAnalysisService(
                "DemoMedicine",
                "headache,nausea," + SEVERE_PHRASES,
                new TriageService(SEVERE_PHRASES),
                mlClient
        );

        AdrAnalysisResponse response = analysisService.analyze(new AdrAnalysisRequest(
                "DemoMedicine",
                "500 mg",
                "Headache and nausea",
                "Synthetic demonstration test."
        ));

        assertEquals(AdrAnalysisResponse.Priority.MEDIUM, response.priority());
        assertTrue(response.mlAvailable());
        assertEquals("ROUTINE_REVIEW", response.mlPrediction());
        assertEquals("ROUTINE_REVIEW", response.predictedCategory());
        assertEquals("NO_SEVERE_WARNING_MATCHED", response.ruleBasedSafetyFlag());
        assertEquals(0.85, response.modelProbabilities().get("ROUTINE_REVIEW"));
    }
}
