package com.pharmashiled.pharmashiled.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 254) String identity,
        @NotBlank @Size(max = 64) String password
) {
}
