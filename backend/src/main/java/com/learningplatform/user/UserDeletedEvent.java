package com.learningplatform.user;

import java.util.UUID;

/** Lets other features clean up what the database can't delete by itself. */
public record UserDeletedEvent(UUID userId) {}
