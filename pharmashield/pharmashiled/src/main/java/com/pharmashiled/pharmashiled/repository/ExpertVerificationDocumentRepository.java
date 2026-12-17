package com.pharmashiled.pharmashiled.repository;
import com.pharmashiled.pharmashiled.entity.ExpertVerificationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface ExpertVerificationDocumentRepository extends JpaRepository<ExpertVerificationDocument,String> { List<ExpertVerificationDocument> findByApplicationId(String id); Optional<ExpertVerificationDocument> findByIdAndApplicationId(String id,String applicationId); }
