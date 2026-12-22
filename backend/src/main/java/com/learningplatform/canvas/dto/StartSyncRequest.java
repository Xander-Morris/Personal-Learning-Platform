package com.learningplatform.canvas.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record StartSyncRequest(
        @NotNull(message = "Choose your Canvas site")
        @Size(max = 255, message = "Use at most 255 characters")
        @Pattern(regexp = "https://[A-Za-z0-9.-]+(:\\d+)?", message = "Use an https address without a path")
        String canvasOrigin,

        @NotNull(message = "Choose at least one class")
        @Size(min = 1, max = 200, message = "Choose 1 to 200 classes")
        // Canvas writes some IDs as "1234~567".
        List<@NotNull(message = "Not a Canvas ID")
             @Pattern(regexp = "[0-9~]{1,64}", message = "Not a Canvas ID") String> courseIds) {}
