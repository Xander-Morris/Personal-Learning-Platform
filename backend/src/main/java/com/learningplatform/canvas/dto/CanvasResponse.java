package com.learningplatform.canvas.dto;

/** Both are null until the first sync. */
public record CanvasResponse(String origin, SyncResponse latestSync) {}
