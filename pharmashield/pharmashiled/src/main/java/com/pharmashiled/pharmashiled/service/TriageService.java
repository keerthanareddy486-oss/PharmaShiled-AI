package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse.Priority;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Service
public class TriageService {

    private final List<String> highPriorityKeywords;

    public TriageService(
            @Value("${pharmashield.analysis.high-priority-keywords}") String configuredKeywords
    ) {
        highPriorityKeywords = Arrays.stream(configuredKeywords.split(","))
                .map(String::trim)
                .filter(keyword -> !keyword.isEmpty())
                .map(keyword -> keyword.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    public Assessment assess(List<String> matchedKeywords) {
        List<String> warningKeywords = matchedKeywords.stream()
                .filter(highPriorityKeywords::contains)
                .toList();

        if (!warningKeywords.isEmpty()) {
            return new Assessment(
                    Priority.HIGH,
                    warningKeywords,
                    "Demo rules matched severe warning keyword(s): " + String.join(", ", warningKeywords)
                            + ". Prompt human assessment is recommended; this is not a diagnosis.",
                    true
            );
        }

        if (matchedKeywords.size() >= 2) {
            return new Assessment(
                    Priority.MEDIUM,
                    List.of(),
                    "Demo rules matched multiple configured symptom keywords: "
                            + String.join(", ", matchedKeywords)
                            + ". Additional human assessment is recommended; keyword matches do not establish cause.",
                    true
            );
        }

        String matchedTerms = matchedKeywords.isEmpty() ? "none" : String.join(", ", matchedKeywords);
        return new Assessment(
                Priority.LOW,
                List.of(),
                "No high-priority warning keywords matched among the configured symptom terms (matched: "
                        + matchedTerms
                        + "). This does not mean the report is safe; human review is still recommended.",
                true
        );
    }

    public record Assessment(
            Priority priority,
            List<String> matchedWarningKeywords,
            String explanation,
            boolean requiresHumanReview
    ) {
    }
}
