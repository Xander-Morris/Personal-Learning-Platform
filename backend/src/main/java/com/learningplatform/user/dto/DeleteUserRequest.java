package com.learningplatform.user.dto;

import jakarta.validation.constraints.NotBlank;

public record DeleteUserRequest(@NotBlank(message = "Enter your password") String password) {}
