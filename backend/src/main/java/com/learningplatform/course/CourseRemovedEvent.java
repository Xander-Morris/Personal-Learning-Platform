package com.learningplatform.course;

import java.util.UUID;

/** Someone removed a class from this site. */
public record CourseRemovedEvent(UUID userId, String canvasOrigin, String canvasId) {}
