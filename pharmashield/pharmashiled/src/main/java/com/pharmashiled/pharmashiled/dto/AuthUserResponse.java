package com.pharmashiled.pharmashiled.dto;

public record AuthUserResponse(
        String userId,
        String fullName,
        String email,
        String username,
        String role,
        String redirectPath,
        String accountStatus
) {
}
