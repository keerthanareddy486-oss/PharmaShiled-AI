package com.pharmashiled.pharmashiled.assistant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AssistantLlmClient {

    private static final JsonMapper RESPONSE_MAPPER = JsonMapper.builder().build();

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public AssistantLlmClient(
            @Value("${pharmashield.assistant.llm.base-url:}") String baseUrl,
            @Value("${pharmashield.assistant.llm.api-key:}") String apiKey,
            @Value("${pharmashield.assistant.llm.model:}") String model,
            @Value("${pharmashield.assistant.llm.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${pharmashield.assistant.llm.read-timeout-ms:12000}") int readTimeoutMs
    ) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.connectTimeoutMs = Math.max(1, connectTimeoutMs);
        this.readTimeoutMs = Math.max(1, readTimeoutMs);
    }

    public boolean isConfigured() {
        return !apiKey.isBlank() && !model.isBlank() && isAllowedBaseUrl(baseUrl);
    }

    public String complete(String systemPrompt, String userPrompt, List<AssistantTurn> history) {
        if (!isConfigured()) {
            throw new IllegalStateException("Assistant language model is not configured.");
        }

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        if (history != null) {
            history.stream().skip(Math.max(0, history.size() - 8)).forEach(turn ->
                    messages.add(Map.of("role", turn.role(), "content", turn.content())));
        }
        messages.add(Map.of("role", "user", "content", userPrompt));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.2);
        body.put("max_tokens", 900);

        try {
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
            requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
            String responseBody = RestClient.builder()
                    .baseUrl(baseUrl)
                    .requestFactory(requestFactory)
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .build()
                    .post()
                    .uri("/chat/completions")
                    .body(body)
                    .retrieve()
                    .body(String.class);
            JsonNode response;
            try {
                response = responseBody == null ? null : RESPONSE_MAPPER.readTree(responseBody);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Assistant provider returned an invalid response.");
            }
            JsonNode content = response == null ? null : response.path("choices").path(0)
                    .path("message").path("content");
            String answer = content != null && content.isTextual() ? content.asText().trim() : "";
            if (answer.isBlank()) {
                throw new IllegalStateException("Assistant provider returned an invalid response.");
            }
            return answer;
        } catch (RestClientException | IllegalArgumentException exception) {
            throw new IllegalStateException("Assistant provider request failed.");
        }
    }

    private static boolean isAllowedBaseUrl(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            if (uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getQuery() != null || uri.getFragment() != null) {
                return false;
            }
            if ("https".equalsIgnoreCase(uri.getScheme())) {
                return true;
            }
            String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
            return "http".equalsIgnoreCase(uri.getScheme())
                    && (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1"));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
