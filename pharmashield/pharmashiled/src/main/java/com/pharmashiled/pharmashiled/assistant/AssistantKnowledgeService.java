package com.pharmashiled.pharmashiled.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AssistantKnowledgeService {

    private static final Map<String, String> LABEL_SECTIONS = new LinkedHashMap<>();
    private static final Pattern SEARCH_TERM = Pattern.compile("[^\\p{L}\\p{N} -]");

    static {
        LABEL_SECTIONS.put("boxed_warning", "Boxed warning");
        LABEL_SECTIONS.put("warnings", "Warnings");
        LABEL_SECTIONS.put("adverse_reactions", "Adverse reactions");
        LABEL_SECTIONS.put("contraindications", "Contraindications");
        LABEL_SECTIONS.put("drug_interactions", "Drug interactions");
        LABEL_SECTIONS.put("use_in_specific_populations", "Use in specific populations");
    }

    private final RestClient openFdaClient;

    public AssistantKnowledgeService(
            @Value("${pharmashield.assistant.openfda-url:https://api.fda.gov}") String openFdaUrl
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.openFdaClient = RestClient.builder()
                .baseUrl(openFdaUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public List<AssistantCitation> retrieveDrugLabel(String medicineName, String question) {
        if (medicineName == null || medicineName.isBlank()) {
            return List.of();
        }

        String safeName = SEARCH_TERM.matcher(medicineName.trim()).replaceAll(" ")
                .replaceAll("\\s+", " ").trim();
        if (safeName.isBlank()) {
            return List.of();
        }

        String quotedName = "\"" + safeName.toLowerCase(Locale.ROOT) + "\"";
        String search = "openfda.generic_name:" + quotedName + " OR openfda.brand_name:" + quotedName;
        JsonNode root;
        try {
            root = openFdaClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/drug/label.json")
                            .queryParam("search", search)
                            .queryParam("limit", 5)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException | IllegalArgumentException exception) {
            return List.of();
        }

        JsonNode results = root == null ? null : root.path("results");
        if (results == null || !results.isArray()) {
            return List.of();
        }

        List<AssistantCitation> citations = new ArrayList<>();
        for (JsonNode label : results) {
            String product = firstLabel(label.path("openfda").path("brand_name"),
                    label.path("openfda").path("generic_name"), medicineName);
            String updatedAt = label.path("effective_time").asText("");
            for (Map.Entry<String, String> section : LABEL_SECTIONS.entrySet()) {
                String excerpt = readText(label.path(section.getKey()));
                if (excerpt.isBlank()) {
                    continue;
                }
                citations.add(new AssistantCitation(
                        product + " — " + section.getValue(),
                        "U.S. FDA openFDA drug labeling",
                        "United States",
                        "https://open.fda.gov/apis/drug/label/",
                        excerpt.substring(0, Math.min(excerpt.length(), 2200)),
                        updatedAt
                ));
            }
        }

        String questionText = question == null ? "" : question.toLowerCase(Locale.ROOT);
        citations.sort((left, right) -> Integer.compare(
                relevance(right.title() + " " + right.excerpt(), questionText),
                relevance(left.title() + " " + left.excerpt(), questionText)
        ));
        return citations.stream().limit(5).toList();
    }

    public List<AssistantCitation> generalSources(AssistantIntent intent) {
        List<AssistantCitation> sources = new ArrayList<>();
        sources.add(new AssistantCitation(
                "FDA drug label information",
                "U.S. Food and Drug Administration",
                "United States",
                "https://open.fda.gov/apis/drug/label/",
                "Drug labels are reference information. Check the label for the exact product and jurisdiction; do not treat this assistant as a substitute for a qualified healthcare professional.",
                ""
        ));
        if (intent == AssistantIntent.ADR_GUIDANCE || intent == AssistantIntent.REPORT_DRAFT) {
            sources.add(new AssistantCitation(
                    "Suspected ADR reporting information and forms",
                    "Indian Pharmacopoeia Commission — Pharmacovigilance Programme of India",
                    "India",
                    "https://ipc.gov.in/PvPI/adr.html",
                    "PvPI provides suspected ADR reporting forms and information for healthcare professionals and patients. Follow the official reporting process for submissions.",
                    ""
            ));
            sources.add(new AssistantCitation(
                    "CDSCO alerts",
                    "Central Drugs Standard Control Organisation",
                    "India",
                    "https://www.cdsco.gov.in/opencms/opencms/en/Notifications/Alerts",
                    "Use the official CDSCO alerts page for Indian regulatory notices.",
                    ""
            ));
        }
        return List.copyOf(sources);
    }

    private static String readText(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) {
            return "";
        }
        if (value.isArray()) {
            List<String> entries = new ArrayList<>();
            value.forEach(item -> {
                if (item.isTextual() && !item.asText().isBlank()) {
                    entries.add(item.asText());
                }
            });
            return String.join(" ", entries);
        }
        return value.isTextual() ? value.asText() : "";
    }

    private static String firstLabel(JsonNode primary, JsonNode secondary, String fallback) {
        String value = firstArrayText(primary);
        if (value.isBlank()) {
            value = firstArrayText(secondary);
        }
        return value.isBlank() ? fallback : value;
    }

    private static String firstArrayText(JsonNode node) {
        return node != null && node.isArray() && !node.isEmpty() ? node.get(0).asText("") : "";
    }

    private static int relevance(String text, String question) {
        if (question.isBlank()) {
            return 0;
        }
        int score = 0;
        for (String term : question.split("[^\\p{L}\\p{N}]+")) {
            if (term.length() > 3 && text.toLowerCase(Locale.ROOT).contains(term)) {
                score++;
            }
        }
        return score;
    }
}
