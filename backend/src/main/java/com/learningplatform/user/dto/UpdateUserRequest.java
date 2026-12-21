package com.learningplatform.user.dto;

import jakarta.validation.constraints.Size;

/** A field that is left out keeps its current value. */
public record UpdateUserRequest(
        @Size(min = 1, max = 100, message = "Use 1 to 100 characters")
        String firstName,

        @Size(min = 1, max = 100, message = "Use 1 to 100 characters")
        String lastName) {

    public UpdateUserRequest {
        firstName = firstName == null ? null : firstName.strip();
        lastName = lastName == null ? null : lastName.strip();
    }
}
