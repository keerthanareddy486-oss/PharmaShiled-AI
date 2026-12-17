package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.dto.AdrReportRequest;
import com.pharmashiled.pharmashiled.dto.AdrReportResponse;
import com.pharmashiled.pharmashiled.security.AppUserDetails;
import com.pharmashiled.pharmashiled.service.AdrReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class AdrReportController {

    private final AdrReportService adrReportService;

    public AdrReportController(AdrReportService adrReportService) {
        this.adrReportService = adrReportService;
    }

    @PostMapping
    public ResponseEntity<AdrReportResponse> createReport(
            @Valid @RequestBody AdrReportRequest request,
            @AuthenticationPrincipal AppUserDetails principal
    ) {
        AdrReportResponse report = adrReportService.createReport(request, principal.getUser());
        URI location = URI.create("/api/reports/" + report.id());
        return ResponseEntity.created(location).body(report);
    }

    @GetMapping
    public List<AdrReportResponse> getAllReports(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam(required = false) ReviewStatus status
    ) {
        return adrReportService.getReports(principal.getUser().getId(), principal.canReviewReports(), status);
    }

    @GetMapping("/{id}")
    public AdrReportResponse getReportById(
            @PathVariable String id,
            @AuthenticationPrincipal AppUserDetails principal
    ) {
        return adrReportService.getReportById(id, principal.getUser().getId(), principal.canReviewReports());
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
                "message", "Invalid request body. Use the required field types and reactionDate format YYYY-MM-DD."
        ));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of(
                "message", exception.getReason() == null ? "Request failed" : exception.getReason()
        ));
    }
}
