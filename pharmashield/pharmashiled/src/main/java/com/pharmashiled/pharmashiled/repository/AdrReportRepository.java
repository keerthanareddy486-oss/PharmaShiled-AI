package com.pharmashiled.pharmashiled.repository;

import com.pharmashiled.pharmashiled.entity.AdrReport;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface AdrReportRepository extends JpaRepository<AdrReport, String> {

    List<AdrReport> findAllByOwner_IdOrderByCreatedAtDesc(String ownerId);

    List<AdrReport> findAllByOrderByCreatedAtDesc();

    List<AdrReport> findAllByReviewStatusOrderByCreatedAtDesc(com.pharmashiled.pharmashiled.enums.ReviewStatus status);

    List<AdrReport> findAllByOwner_IdAndReviewStatusOrderByCreatedAtDesc(
            String ownerId, com.pharmashiled.pharmashiled.enums.ReviewStatus status);

    Optional<AdrReport> findByIdAndOwner_Id(String id, String ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select report from AdrReport report where report.id = :id")
    Optional<AdrReport> findByIdForUpdate(@Param("id") String id);
}
