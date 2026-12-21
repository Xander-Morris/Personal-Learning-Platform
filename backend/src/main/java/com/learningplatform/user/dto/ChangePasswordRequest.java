package com.learningplatform.user.dto;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
        @NotBlank(message = "Enter your current password") String currentPassword,
        @ValidPassword String newPassword) {}
