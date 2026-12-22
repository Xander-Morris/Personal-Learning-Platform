package com.learningplatform.canvas.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ClassChoiceRequest(
        @NotNull(message = "Choose your Canvas site")
        @Size(max = 255, message = "Use at most 255 characters")
        @Pattern(regexp = "https://[A-Za-z0-9.-]+(:\\d+)?", message = "Use an https address without a path")
        String canvasOrigin,

        @NotNull(message = "Switch the class on or off")
        Boolean included) {}
