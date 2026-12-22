package com.learningplatform.study.today;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.learningplatform.study.today.SnapshotLoader.Course;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class TodayService {
    private final SnapshotLoader loader;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    record Page(Instant updatedAt, boolean hasCurrentClasses, @JsonUnwrapped Today today) {}

    @Transactional(readOnly = true)
    Page get(UUID userId) {
        List<Course> courses = loader.currentCourses(userId);
        Instant updatedAt = courses.stream().map(Course::syncedAt).max(Timestamp::compareTo).map(Timestamp::toInstant)
                .orElse(null);
        return new Page(updatedAt, !courses.isEmpty(), Ranking.rank(loader.load(userId, courses), LocalDate.now(clock)));
    }

    @Transactional
    UUID dismissWork(UUID userId, UUID assignmentId) {
        return save(userId, "assignments", "assignment_id", assignmentId, Set.of());
    }

    @Transactional
    UUID dismissTopic(UUID userId, UUID topicId) {
        var snapshot = loader.load(userId, loader.currentCourses(userId));
        return save(userId, "topics", "topic_id", topicId, Ranking.reasonKeys(snapshot, LocalDate.now(clock), topicId));
    }

    /** The table and column names are always ours, never from a request. */
    private UUID save(UUID userId, String table, String column, UUID id, Set<String> reasons) {
        return jdbc.sql("""
                INSERT INTO dismissals (id, user_id, %2$s, reasons)
                SELECT gen_random_uuid(), c.user_id, item.id, CAST(:reasons AS JSONB) FROM %1$s item
                JOIN courses c ON c.id = item.course_id WHERE item.id = :id AND c.user_id = :user
                ON CONFLICT (user_id, %2$s) DO UPDATE SET reasons = excluded.reasons
                RETURNING id
                """.formatted(table, column)).param("user", userId).param("id", id)
                .param("reasons", json.writeValueAsString(reasons)).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    void undo(UUID userId, UUID dismissalId) {
        if (jdbc.sql("DELETE FROM dismissals WHERE id = :id AND user_id = :user").param("id", dismissalId)
                .param("user", userId).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
