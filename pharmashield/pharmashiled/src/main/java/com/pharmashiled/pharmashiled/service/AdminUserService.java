package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.AuthUserResponse;
import com.pharmashiled.pharmashiled.dto.RoleUpdateRequest;
import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;

@Service
public class AdminUserService {

    private final AppUserRepository appUserRepository;
    private final AuthService authService;

    public AdminUserService(AppUserRepository appUserRepository, AuthService authService) {
        this.appUserRepository = appUserRepository;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public List<AuthUserResponse> getUsers() {
        return appUserRepository.findAll().stream()
                .sorted(Comparator.comparing(AppUser::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(authService::toResponse)
                .toList();
    }

    @Transactional
    public AuthUserResponse changeRole(String userId, RoleUpdateRequest request) {
        if (request.role() == AppRole.MEDICAL_EXPERT || request.role() == AppRole.RESEARCHER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Expert and researcher access is granted only after verification approval.");
        }
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        if (user.getAccountStatus() != com.pharmashiled.pharmashiled.enums.AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pending or rejected accounts can only be changed through verification review.");
        }
        if (user.getRole() == AppRole.ADMIN
                && request.role() != AppRole.ADMIN
                && appUserRepository.countByRole(AppRole.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last administrator cannot be demoted.");
        }
        user.changeRole(request.role());
        return authService.toResponse(appUserRepository.save(user));
    }

}
