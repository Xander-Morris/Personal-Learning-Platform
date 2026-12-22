package com.learningplatform.canvas.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.learningplatform.canvas.SkippedPart;
import com.learningplatform.canvas.SyncStatus;

public record SyncResponse(UUID id, SyncStatus status, List<String> courseIds, int coursesTotal, int coursesDone, int filesTotal,
        int filesDone, String currentStep, List<SkippedPart> skipped, Instant startedAt, Instant finishedAt) {}
