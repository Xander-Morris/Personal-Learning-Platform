package com.learningplatform.canvas.dto;

import java.time.Instant;
import java.util.UUID;

/** The only time the token is shown. */
public record StartedSync(UUID id, String token, Instant expiresAt) {}
