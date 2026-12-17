package com.pharmashiled.pharmashiled.assistant;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class AssistantPrivacyGuard {

    private static final Pattern EMAIL = Pattern.compile(
            "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"
    );
    private static final Pattern PHONE_CANDIDATE = Pattern.compile(
            "(?<!\\w)\\+?\\d[\\d().\\s-]{7,}\\d(?!\\w)"
    );
    private static final Pattern IDENTIFIER_FIELD = Pattern.compile(
            "(?i)\\b(?:patient\\s+name|patient\\s+id|full\\s+name|email|e-mail|phone|mobile|address|"
                    + "mrn|medical\\s+record(?:\\s+(?:number|id))?|date\\s+of\\s+birth|dob)"
                    + "\\s*(?:is|:|=)?\\s*[A-Z0-9][A-Z0-9@._/# -]{0,63}"
    );
    private static final Pattern NAMED_PERSON_CONTEXT = Pattern.compile(
            "(?i:\\b(?:patient\\s+is|name\\s+is|reported\\s+by)\\s+)"
                    + "[A-Z][a-z]+\\s+[A-Z][a-z]+\\b"
    );
    private static final Pattern HONORIFIC_NAME = Pattern.compile(
            "\\b(?:Mr|Mrs|Ms|Dr)\\.?\\s+[A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?\\b"
    );

    public boolean containsPotentialIdentifier(AssistantChatRequest request) {
        List<String> values = new ArrayList<>();
        values.add(request.message());
        values.add(request.medicineName());
        if (request.history() != null) {
            request.history().forEach(turn -> values.add(turn.content()));
        }
        AdrAnalysisRequest analysis = request.analysisRequest();
        if (analysis != null) {
            values.add(analysis.medicineName());
            values.add(analysis.dosage());
            values.add(analysis.reportedSymptoms());
            values.add(analysis.description());
        }
        return values.stream().filter(value -> value != null && !value.isBlank())
                .anyMatch(AssistantPrivacyGuard::containsPotentialIdentifier);
    }

    private static boolean containsPotentialIdentifier(String value) {
        if (EMAIL.matcher(value).find()
                || IDENTIFIER_FIELD.matcher(value).find()
                || NAMED_PERSON_CONTEXT.matcher(value).find()
                || HONORIFIC_NAME.matcher(value).find()) {
            return true;
        }

        Matcher phoneMatcher = PHONE_CANDIDATE.matcher(value);
        while (phoneMatcher.find()) {
            long digits = phoneMatcher.group().chars().filter(Character::isDigit).count();
            if (digits >= 10) {
                return true;
            }
        }
        return false;
    }
}
