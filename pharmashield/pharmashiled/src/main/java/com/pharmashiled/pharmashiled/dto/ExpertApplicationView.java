package com.pharmashiled.pharmashiled.dto;
import com.pharmashiled.pharmashiled.entity.ExpertVerificationApplication;
import com.pharmashiled.pharmashiled.entity.ExpertVerificationDocument;
import java.time.LocalDateTime;
import java.util.List;
public record ExpertApplicationView(String applicationId,String userId,String fullName,String email,String username,String requestedRole,String designation,String institution,String qualificationDetails,String status,String rejectionReason,LocalDateTime createdAt,LocalDateTime reviewedAt,List<DocumentInfo> documents) {
 public static ExpertApplicationView from(ExpertVerificationApplication a,List<ExpertVerificationDocument> docs){var u=a.getUser();return new ExpertApplicationView(a.getId(),u.getId(),u.getFullName(),u.getEmail(),u.getUsername(),a.getRequestedRole().name(),a.getDesignation(),a.getInstitution(),a.getQualificationDetails(),a.getStatus().name(),a.getRejectionReason(),a.getCreatedAt(),a.getReviewedAt(),docs.stream().map(d->new DocumentInfo(d.getId(),d.getOriginalFilename(),d.getContentType(),d.getSizeBytes())).toList());}
 public record DocumentInfo(String documentId,String filename,String contentType,long sizeBytes){}
}
