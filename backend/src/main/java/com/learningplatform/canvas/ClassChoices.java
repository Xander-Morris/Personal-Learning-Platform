package com.learningplatform.canvas;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.learningplatform.canvas.dto.ClassChoice;
import com.learningplatform.course.CourseRemovedEvent;

import lombok.RequiredArgsConstructor;

/** Which classes were switched on or off by hand. The website decides about all others. */
@Repository
@RequiredArgsConstructor
class ClassChoices {
    private final JdbcClient jdbc;

    List<ClassChoice> of(UUID userId) {
        return jdbc.sql("""
                SELECT canvas_origin, canvas_id, included FROM class_choices WHERE user_id = :user
                ORDER BY canvas_origin, canvas_id
                """).param("user", userId).query(ClassChoice.class).list();
    }

    void save(UUID userId, String canvasOrigin, String canvasId, boolean included) {
        jdbc.sql("""
                INSERT INTO class_choices (user_id, canvas_origin, canvas_id, included)
                VALUES (:user, :origin, :canvasId, :included)
                ON CONFLICT (user_id, canvas_origin, canvas_id) DO UPDATE SET included = excluded.included
                """).param("user", userId).param("origin", canvasOrigin.toLowerCase(Locale.ROOT))
                .param("canvasId", canvasId).param("included", included).update();
    }

    /** Otherwise the next refresh would bring a removed class straight back. */
    @EventListener
    void on(CourseRemovedEvent event) {
        save(event.userId(), event.canvasOrigin(), event.canvasId(), false);
    }
}
