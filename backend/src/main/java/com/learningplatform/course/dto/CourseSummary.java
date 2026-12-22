package com.learningplatform.course.dto;

import java.time.Instant;
import java.util.UUID;

/** "current" says whether the site gives guidance on it now. */
public record CourseSummary(UUID id, String canvasId, String name, String code, String termName, String canvasUrl,
        Instant syncedAt, boolean current) {}
