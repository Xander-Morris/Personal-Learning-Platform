package com.learningplatform.course.dto;

import java.time.Instant;
import java.util.UUID;

public record DueAssignment(UUID id, UUID courseId, String courseCode, String name, Instant dueAt, String url) {}
