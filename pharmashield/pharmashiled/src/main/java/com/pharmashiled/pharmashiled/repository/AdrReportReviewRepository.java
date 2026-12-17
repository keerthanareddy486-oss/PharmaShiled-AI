package com.pharmashiled.pharmashiled.repository;

import com.pharmashiled.pharmashiled.entity.AdrReportReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdrReportReviewRepository extends JpaRepository<AdrReportReview, String> {
    Optional<AdrReportReview> findByReport_Id(String reportId);
    boolean existsByReport_Id(String reportId);
}
