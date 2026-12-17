package com.pharmashiled.pharmashiled.repository;
import com.pharmashiled.pharmashiled.entity.ExpertVerificationApplication;
import com.pharmashiled.pharmashiled.enums.AccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ExpertVerificationApplicationRepository extends JpaRepository<ExpertVerificationApplication,String> {
    List<ExpertVerificationApplication> findAllByOrderByCreatedAtDesc();
    List<ExpertVerificationApplication> findByStatusOrderByCreatedAtDesc(AccountStatus status);
    java.util.Optional<ExpertVerificationApplication> findByUser_Id(String userId);
}
