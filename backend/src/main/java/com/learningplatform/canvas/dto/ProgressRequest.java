package com.learningplatform.canvas.dto;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ProgressRequest(
        @Size(max = 300) String currentStep,
        @PositiveOrZero int filesTotal,
        @PositiveOrZero int filesDone) {}
