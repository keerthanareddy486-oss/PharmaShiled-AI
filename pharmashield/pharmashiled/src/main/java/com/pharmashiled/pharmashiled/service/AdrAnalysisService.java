package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse.Priority;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.Collectors;

@Service
public class AdrAnalysisService {

    private static final String DISCLAIMER =
            "Experimental software output from demo rules. Not a medical diagnosis or validated clinical risk score.";

    private final List<KeywordPattern> demoMedicines;
    private final List<KeywordPattern> symptomKeywords;
    private final TriageService triageService;
    private final AdrMlClientService adrMlClientService;

    public AdrAnalysisService(
            @Value("${pharmashield.analysis.demo-medicines}") String configuredMedicines,
            @Value("${pharmashield.analysis.symptom-keywords}") String configuredSymptoms,
            TriageService triageService,
            AdrMlClientService adrMlClientService
    ) {
        demoMedicines = parseKeywords(configuredMedicines).stream()
                .map(KeywordPattern::from)
                .toList();
        symptomKeywords = parseKeywords(configuredSymptoms).stream()
                .map(keyword -> KeywordPattern.from(keyword.toLowerCase(Locale.ROOT), keyword))
                .toList();
        this.triageService = triageService;
        this.adrMlClientService = adrMlClientService;
    }

    public AdrAnalysisResponse analyze(AdrAnalysisRequest request) {
        return analyze(request, true);
    }

    public AdrAnalysisResponse analyzeWithoutMl(AdrAnalysisRequest request) {
        return analyze(request, false);
    }

    private AdrAnalysisResponse analyze(AdrAnalysisRequest request, boolean includeMl) {
        String suppliedText = Stream.of(
                        request.medicineName(),
                        request.dosage(),
                        request.reportedSymptoms(),
                        request.description()
                )
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
        String symptomText = Stream.of(request.reportedSymptoms(), request.description())
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));

        List<String> identifiedMedicines = demoMedicines.stream()
                .filter(medicine -> medicine.matches(suppliedText))
                .map(KeywordPattern::keyword)
                .toList();
        String medicineName = identifiedMedicines.size() == 1 ? identifiedMedicines.get(0) : null;

        List<String> matchedKeywords = symptomKeywords.stream()
                .filter(keyword -> keyword.matches(symptomText))
                .map(KeywordPattern::keyword)
                .toList();
        List<String> extractedSymptoms = matchedKeywords.stream()
                .map(AdrAnalysisService::toDisplayName)
                .toList();

        TriageService.Assessment assessment = triageService.assess(matchedKeywords);
        String explanation = buildExplanation(identifiedMedicines, assessment.explanation());
        var mlPrediction = includeMl ? adrMlClientService.predict(request) : null;
        boolean mlAvailable = isValidMlPrediction(mlPrediction);

        if (mlAvailable) {
            explanation += " Experimental ML model output: " + mlPrediction.predictedCategory()
                    + ". This output is not a clinical risk score.";
        } else if (includeMl) {
            explanation += " Experimental ML prediction is unavailable or invalid. Java rule-based safety and priority assessment remain active.";
        } else {
            explanation += " ML inference was skipped for this summary; priority uses Java demo rules only.";
        }

        return new AdrAnalysisResponse(
                medicineName,
                identifiedMedicines,
                request.reportedSymptoms(),
                extractedSymptoms,
                matchedKeywords,
                assessment.matchedWarningKeywords(),
                assessment.priority(),
                explanation,
                assessment.requiresHumanReview(),
                DISCLAIMER,
                mlAvailable,
                mlAvailable ? mlPrediction.modelPrediction() : null,
                mlAvailable ? mlPrediction.predictedCategory() : null,
                mlAvailable ? mlPrediction.ruleBasedSafetyFlag() : null,
                mlAvailable && mlPrediction.modelProbabilities() != null
                        ? mlPrediction.modelProbabilities()
                        : java.util.Map.of(),
                mlAvailable && mlPrediction.matchedSeverePhrases() != null
                        ? mlPrediction.matchedSeverePhrases()
                        : List.of()
        );
    }

    private static boolean isValidMlPrediction(
            com.pharmashiled.pharmashiled.dto.AdrMlPredictionResponse prediction
    ) {
        if (prediction == null
                || !isReviewCategory(prediction.modelPrediction())
                || !isReviewCategory(prediction.predictedCategory())
                || prediction.matchedSeverePhrases() == null) {
            return false;
        }

        boolean severeWarning = "SEVERE_WARNING_MATCHED".equals(prediction.ruleBasedSafetyFlag());
        if (!severeWarning && !"NO_SEVERE_WARNING_MATCHED".equals(prediction.ruleBasedSafetyFlag())) {
            return false;
        }
        if (severeWarning != !prediction.matchedSeverePhrases().isEmpty()) {
            return false;
        }

        boolean reviewRequired = severeWarning || "REVIEW_REQUIRED".equals(prediction.predictedCategory());
        return (!severeWarning || "REVIEW_REQUIRED".equals(prediction.predictedCategory()))
                && prediction.requiresHumanReview() == reviewRequired;
    }

    private static boolean isReviewCategory(String category) {
        return "REVIEW_REQUIRED".equals(category) || "ROUTINE_REVIEW".equals(category);
    }

    private static List<String> parseKeywords(String configuredKeywords) {
        return Arrays.stream(configuredKeywords.split(","))
                .map(String::trim)
                .filter(keyword -> !keyword.isEmpty())
                .distinct()
                .toList();
    }

    private record KeywordPattern(String keyword, Pattern pattern) {
        static KeywordPattern from(String keyword) {
            return from(keyword, keyword);
        }

        static KeywordPattern from(String keyword, String phrase) {
            String expression = "(?iu)(?<![\\p{L}\\p{N}])" + Pattern.quote(phrase)
                    + "(?![\\p{L}\\p{N}])";
            return new KeywordPattern(keyword, Pattern.compile(expression));
        }

        boolean matches(String text) {
            return pattern.matcher(text).find();
        }
    }

    private static String toDisplayName(String keyword) {
        return Character.toUpperCase(keyword.charAt(0)) + keyword.substring(1);
    }

    private static String buildExplanation(
            List<String> identifiedMedicines,
            String triageExplanation
    ) {
        String medicineExplanation;
        if (identifiedMedicines.isEmpty()) {
            medicineExplanation = "No medicine from the configured demo list matched the supplied text.";
        } else if (identifiedMedicines.size() > 1) {
            medicineExplanation = "Multiple medicines from the configured demo list matched; no single medicine was selected.";
        } else {
            medicineExplanation = "A medicine from the configured demo list was matched.";
        }
        return medicineExplanation + " " + triageExplanation;
    }
}
