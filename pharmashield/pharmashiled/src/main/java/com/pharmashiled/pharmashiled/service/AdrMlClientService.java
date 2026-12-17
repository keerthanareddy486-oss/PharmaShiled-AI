package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import com.pharmashiled.pharmashiled.dto.AdrMlPredictionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdrMlClientService {

    private final RestClient restClient;

    public AdrMlClientService(
            @Value("${pharmashield.ml.url}") String mlUrl,
            @Value("${pharmashield.ml.connect-timeout-ms:1500}") int connectTimeoutMs,
            @Value("${pharmashield.ml.read-timeout-ms:3000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder()
                .baseUrl(mlUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public AdrMlPredictionResponse predict(AdrAnalysisRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("medicine_name", request.medicineName());
        payload.put("reported_symptoms", request.reportedSymptoms());
        payload.put("description", request.description());

        try {
            AdrMlPredictionResponse response = restClient.post()
                    .uri("/predict")
                    .body(payload)
                    .retrieve()
                    .body(AdrMlPredictionResponse.class);
            return response == null ? unavailableResponse(request) : response;
        } catch (RestClientException | IllegalArgumentException exception) {
            return unavailableResponse(request);
        }
    }

    private static AdrMlPredictionResponse unavailableResponse(AdrAnalysisRequest request) {
        return new AdrMlPredictionResponse(
                request.medicineName(),
                request.reportedSymptoms(),
                null,
                null,
                Map.of(),
                "ML_UNAVAILABLE",
                List.of(),
                false,
                "The experimental ML service is unavailable. Rule-based safety and priority assessment remain active."
        );
    }
}
