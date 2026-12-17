package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.dto.DashboardSummaryResponse;
import com.pharmashiled.pharmashiled.service.DashboardService;
import com.pharmashiled.pharmashiled.security.AppUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public DashboardSummaryResponse getSummary(@AuthenticationPrincipal AppUserDetails principal) {
        return dashboardService.getSummary(principal.getUser().getId(), principal.canReviewReports());
    }
}
