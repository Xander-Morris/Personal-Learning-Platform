package com.learningplatform.canvas.dto;

import jakarta.validation.constraints.NotNull;

/** Whether to leave out the card that offers to connect Canvas. */
public record CardRequest(@NotNull Boolean hidden) {}
