package com.pharmashiled.pharmashiled.entity;

import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.enums.AccountStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "expert_verification_applications")
public class ExpertVerificationApplication {
    @Id @Column(length = 36, nullable = false, updatable = false)
    private String id = UUID.randomUUID().toString();
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private AppUser user;
    @Enumerated(EnumType.STRING) @Column(name = "requested_role", nullable = false, length = 32)
    private AppRole requestedRole;
    @Column(nullable = false, length = 120) private String designation;
    @Column(nullable = false, length = 180) private String institution;
    @Column(name = "qualification_details", nullable = false, length = 1000) private String qualificationDetails;
    @Column(name = "consent_at", nullable = false) private LocalDateTime consentAt;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private AccountStatus status = AccountStatus.PENDING_VERIFICATION;
    @Column(name = "rejection_reason", length = 1000) private String rejectionReason;
    @Column(name = "reviewed_by", length = 36) private String reviewedBy;
    @Column(name = "reviewed_at") private LocalDateTime reviewedAt;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    protected ExpertVerificationApplication() {}
    public ExpertVerificationApplication(AppUser user, AppRole requestedRole, String designation, String institution, String qualificationDetails) {
        this.user=user; this.requestedRole=requestedRole; this.designation=designation; this.institution=institution; this.qualificationDetails=qualificationDetails; this.consentAt=LocalDateTime.now();
    }
    public void decide(boolean approve, String reason, String adminId) { if (status != AccountStatus.PENDING_VERIFICATION) throw new IllegalStateException("Application has already been reviewed."); status=approve?AccountStatus.ACTIVE:AccountStatus.REJECTED; rejectionReason=reason; reviewedBy=adminId; reviewedAt=LocalDateTime.now(); }
    public String getId(){return id;} public AppUser getUser(){return user;} public AppRole getRequestedRole(){return requestedRole;} public String getDesignation(){return designation;} public String getInstitution(){return institution;} public String getQualificationDetails(){return qualificationDetails;} public LocalDateTime getConsentAt(){return consentAt;} public AccountStatus getStatus(){return status;} public String getRejectionReason(){return rejectionReason;} public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getReviewedAt(){return reviewedAt;}
}
