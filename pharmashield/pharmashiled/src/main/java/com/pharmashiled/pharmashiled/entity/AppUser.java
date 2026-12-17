package com.pharmashiled.pharmashiled.entity;

import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.enums.AccountStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(
        name = "app_users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_app_users_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_app_users_username", columnNames = "username")
        }
)
public class AppUser {

    @Id
    @Column(nullable = false, updatable = false, length = 36)
    private String id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 32)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 60)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AppRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 24)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AppUser() {
    }

    public AppUser(String fullName, String email, String username, String passwordHash, AppRole role) {
        this.id = UUID.randomUUID().toString();
        this.fullName = fullName;
        this.email = email;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    @PrePersist
    void setCreatedAt() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(ZoneOffset.UTC);
        }
    }

    public void changeRole(AppRole role) {
        this.role = role;
    }

    public void submitForVerification() {
        this.role = AppRole.USER;
        this.accountStatus = AccountStatus.PENDING_VERIFICATION;
    }

    public void approveExpertRole(AppRole role) {
        if (role != AppRole.MEDICAL_EXPERT && role != AppRole.RESEARCHER) {
            throw new IllegalArgumentException("Only expert or researcher roles may be granted by verification.");
        }
        this.role = role;
        this.accountStatus = AccountStatus.ACTIVE;
    }

    public void rejectVerification() {
        this.role = AppRole.USER;
        this.accountStatus = AccountStatus.REJECTED;
    }

    public void reactivateAsPatient() {
        this.role = AppRole.USER;
        this.accountStatus = AccountStatus.ACTIVE;
    }

    public String getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public AppRole getRole() {
        return role;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }
}
