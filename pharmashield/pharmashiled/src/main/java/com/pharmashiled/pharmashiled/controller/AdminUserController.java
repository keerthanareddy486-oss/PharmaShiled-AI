package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.dto.AuthUserResponse;
import com.pharmashiled.pharmashiled.dto.RoleUpdateRequest;
import com.pharmashiled.pharmashiled.service.AdminUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public java.util.List<AuthUserResponse> getUsers() {
        return adminUserService.getUsers();
    }

    @PutMapping("/{userId}/role")
    public AuthUserResponse changeRole(
            @PathVariable String userId,
            @Valid @RequestBody RoleUpdateRequest request
    ) {
        return adminUserService.changeRole(userId, request);
    }
}
