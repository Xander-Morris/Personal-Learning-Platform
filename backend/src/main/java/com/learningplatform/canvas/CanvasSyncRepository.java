package com.learningplatform.canvas;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CanvasSyncRepository extends JpaRepository<CanvasSync, UUID> {
    Optional<CanvasSync> findByTokenHash(String tokenHash);

    Optional<CanvasSync> findByIdAndUserId(UUID id, UUID userId);

    Optional<CanvasSync> findFirstByUserIdOrderByStartedAtDesc(UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CanvasSync s SET s.status = REPLACED, s.finishedAt = :now
            WHERE s.userId = :userId AND s.status = RUNNING
            """)
    void replaceRunning(UUID userId, Instant now);
}
