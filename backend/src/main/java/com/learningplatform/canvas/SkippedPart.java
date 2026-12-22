package com.learningplatform.canvas;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Something that could not be imported, in words for the person who started the sync. */
public record SkippedPart(
        @NotNull @Size(max = 500) String courseName,
        @NotNull @Size(max = 500) String part,
        @NotNull @Size(max = 500) String reason) {}
