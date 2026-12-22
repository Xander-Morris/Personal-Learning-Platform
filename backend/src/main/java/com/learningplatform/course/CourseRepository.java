package com.learningplatform.course;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface CourseRepository extends JpaRepository<Course, UUID> {
    List<Course> findByUserIdOrderByCodeAscNameAsc(UUID userId);

    Optional<Course> findByIdAndUserId(UUID id, UUID userId);

    Optional<Course> findByUserIdAndCanvasOriginAndCanvasId(UUID userId, String canvasOrigin, String canvasId);

    int countByUserIdAndCanvasOriginAndCanvasIdInAndSyncedAtGreaterThanEqual(UUID userId, String canvasOrigin,
            Collection<String> canvasIds, Instant since);
}
