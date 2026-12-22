package com.learningplatform.course.dto;

import java.util.List;

/** The Canvas IDs of files that are new, or have changed since they were stored. */
public record ImportResult(List<String> filesNeeded) {}
