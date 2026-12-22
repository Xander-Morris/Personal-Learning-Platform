package com.learningplatform.canvas;

import java.util.UUID;

/** A sync has ended, successfully or not. Whatever arrived can be used. */
public record SyncFinishedEvent(UUID userId) {}
