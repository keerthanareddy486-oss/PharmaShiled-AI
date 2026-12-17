package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.dto.AdrReviewRequest;
import com.pharmashiled.pharmashiled.dto.AdrReviewResponse;
import com.pharmashiled.pharmashiled.service.AdrReviewService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.pharmashiled.pharmashiled.security.AppUserDetails;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class AdrReviewController {

    private final AdrReviewService adrReviewService;

    public AdrReviewController(AdrReviewService adrReviewService) {
        this.adrReviewService = adrReviewService;
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('MEDICAL_REVIEWER', 'MEDICAL_EXPERT', 'RESEARCHER', 'ADMIN')")
    public AdrReviewResponse reviewReport(
            @PathVariable String id,
            @Valid @RequestBody AdrReviewRequest request,
            @AuthenticationPrincipal AppUserDetails principal
    ) {
        return adrReviewService.reviewReport(id, request, principal.getUser());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationError(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(Map.of(
                "message", "Review request validation failed",
                "errors", errors
        ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableRequest() {
        return ResponseEntity.badRequest().body(Map.of(
                "message", "Invalid review request. Use a valid JSON body and status PENDING, APPROVED, or REJECTED."
        ));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleReviewError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of(
                "message", exception.getReason() == null ? "Review request failed" : exception.getReason()
        ));
    }
}
