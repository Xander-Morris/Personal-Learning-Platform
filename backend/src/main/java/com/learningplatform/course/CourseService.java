package com.learningplatform.course;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.course.dto.CourseSummary;
import com.learningplatform.study.CurrentClasses;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class CourseService {
    private final CourseRepository courses;
    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final Clock clock;

    @Transactional
    List<CourseSummary> list(UUID userId) {
        Set<UUID> current = jdbc.sql("SELECT id FROM (%s) c WHERE user_id = :user".formatted(CurrentClasses.SQL))
                .param("now", Timestamp.from(clock.instant())).param("user", userId).query(UUID.class).set();
        return courses.findByUserIdOrderByCodeAscNameAsc(userId).stream()
                .map(course -> new CourseSummary(course.getId(), course.getCanvasId(), course.getName(),
                        course.getCode(), course.getTermName(), course.getCanvasUrl(), course.getSyncedAt(),
                        current.contains(course.getId())))
                .toList();
    }

    @Transactional
    void delete(UUID userId, UUID courseId) {
        Course course = find(userId, courseId);
        courses.delete(course);
        events.publishEvent(new CourseRemovedEvent(userId, course.getCanvasOrigin(), course.getCanvasId()));
        events.publishEvent(new StoredFilesRemovedEvent(userId + "/" + courseId));
    }

    /** Another account's class looks the same as one that doesn't exist. */
    private Course find(UUID userId, UUID courseId) {
        return courses.findByIdAndUserId(courseId, userId).orElseThrow(CourseService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
