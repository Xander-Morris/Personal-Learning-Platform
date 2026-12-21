package com.learningplatform.user.dto;

import com.learningplatform.user.User;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank(message = "Enter your email")
        @Email(message = "Enter a valid email")
        @Size(max = 100, message = "Use at most 100 characters")
        String email,

        @ValidPassword
        String password,

        @NotBlank(message = "Enter your first name")
        @Size(max = 100, message = "Use at most 100 characters")
        String firstName,

        @NotBlank(message = "Enter your last name")
        @Size(max = 100, message = "Use at most 100 characters")
        String lastName) {

    public CreateUserRequest {
        email = User.normalizeEmail(email);
        firstName = firstName == null ? null : firstName.strip();
        lastName = lastName == null ? null : lastName.strip();
    }
}
