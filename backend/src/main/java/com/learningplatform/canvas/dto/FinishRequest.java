package com.learningplatform.canvas.dto;

import java.util.List;

import com.learningplatform.canvas.SkippedPart;
import com.learningplatform.canvas.SyncStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FinishRequest(
        @NotNull Outcome outcome,
        @NotNull @Size(max = 5000) List<@NotNull @Valid SkippedPart> skipped) {

    /** The ways the extension can end a sync. */
    public enum Outcome {
        DONE, LOGGED_OUT, FAILED;

        public SyncStatus status() {
            return SyncStatus.valueOf(name());
        }
    }
}
