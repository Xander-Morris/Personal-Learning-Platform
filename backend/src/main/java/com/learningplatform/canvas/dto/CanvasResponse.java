package com.learningplatform.canvas.dto;

import java.util.List;

/** The origin and the sync are null until the first sync. */
public record CanvasResponse(String origin, SyncResponse latestSync, List<ClassChoice> choices, boolean cardHidden) {}
