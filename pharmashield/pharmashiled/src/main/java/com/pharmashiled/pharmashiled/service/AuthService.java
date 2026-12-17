package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AuthUserResponse;
import com.pharmashiled.pharmashiled.dto.RegisterRequest;
import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.security.AppUserDetails;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AuthUserResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        String fullName = request.fullName().trim();

        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 UTF-8 bytes.");
        }
        if (appUserRepository.existsByEmailIgnoreCase(email)
                || appUserRepository.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateAccountException();
        }

        AppUser user = new AppUser(
                fullName,
                email,
                username,
                passwordEncoder.encode(request.password()),
                AppRole.USER
        );
        try {
            return toResponse(appUserRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateAccountException();
        }
    }

    @Transactional(readOnly = true)
    public AuthUserResponse toResponse(AppUserDetails userDetails) {
        return toResponse(userDetails.getUser());
    }

    @Transactional(readOnly = true)
    public AuthUserResponse toResponse(AppUser user) {
        return new AuthUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getUsername(),
                user.getRole().name(),
                redirectPath(user),
                user.getAccountStatus().name()
        );
    }

    private static String redirectPath(AppUser user) {
        return switch (user.getAccountStatus()) {
            case PENDING_VERIFICATION -> "/verification-pending.html";
            case REJECTED -> "/application-rejected.html";
            case ACTIVE -> switch (user.getRole()) {
                case USER -> "/index.html";
                case MEDICAL_REVIEWER, MEDICAL_EXPERT, RESEARCHER -> "/frontend/cases.html";
                case ADMIN -> "/dashboard.html";
            };
        };
    }
}
