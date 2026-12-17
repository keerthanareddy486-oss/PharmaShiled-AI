package com.pharmashiled.pharmashiled.dto;

import com.pharmashiled.pharmashiled.enums.AppRole;
import jakarta.validation.constraints.NotNull;

public record RoleUpdateRequest(@NotNull AppRole role) {
}
