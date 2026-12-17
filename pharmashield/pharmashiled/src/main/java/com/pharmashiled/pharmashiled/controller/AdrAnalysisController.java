package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisResponse;
import com.pharmashiled.pharmashiled.service.AdrAnalysisService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/analysis")
public class AdrAnalysisController {

    private final AdrAnalysisService adrAnalysisService;

    public AdrAnalysisController(AdrAnalysisService adrAnalysisService) {
        this.adrAnalysisService = adrAnalysisService;
    }

    @PostMapping("/analyze")
    public AdrAnalysisResponse analyze(@Valid @RequestBody AdrAnalysisRequest request) {
        return adrAnalysisService.analyze(request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationError(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(Map.of(
                "message", "Request validation failed",
                "errors", errors
        ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableRequest() {
        return ResponseEntity.badRequest().body(Map.of(
                "message", "Invalid request body. Check the JSON syntax and field types."
        ));
    }
}
