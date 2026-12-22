package com.learningplatform.canvas;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One run of the extension, from pressing Sync to the last upload. */
@Entity
@Table(name = "canvas_syncs")
// Writes only changed columns, so a late progress report can't undo a status set by another request.
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CanvasSync {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "canvas_origin", nullable = false, updatable = false)
    private String canvasOrigin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SyncStatus status;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "course_ids", nullable = false, updatable = false)
    private List<String> courseIds;

    @Column(name = "courses_done", nullable = false)
    private int coursesDone;

    @Column(name = "files_total", nullable = false)
    private int filesTotal;

    @Column(name = "files_done", nullable = false)
    private int filesDone;

    @Column(name = "current_step")
    private String currentStep;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<SkippedPart> skipped;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    SyncStatus statusAt(Instant now) {
        return status == SyncStatus.RUNNING && !now.isBefore(expiresAt) ? SyncStatus.EXPIRED : status;
    }
}
