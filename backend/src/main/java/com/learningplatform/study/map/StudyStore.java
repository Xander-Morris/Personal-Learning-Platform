package com.learningplatform.study.map;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.learningplatform.canvas.SyncFinishedEvent;
import com.learningplatform.study.CurrentClasses;
import com.learningplatform.study.model.FoundExam;
import com.learningplatform.study.model.FoundTopic;
import com.learningplatform.user.AccountGoneException;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

/** Remembers what the model has read, and the topics it found. */
@Repository
@RequiredArgsConstructor
class StudyStore {
    private static final int MAX_ATTEMPTS = 3;

    /** Everything with contents to read. "part" and "place" say what is most useful first, lowest first. */
    private static final String ITEMS = """
            items AS (
              SELECT course_id, 'ASSIGNMENT' AS kind, id AS item_id, name AS title,
                encode(sha256(convert_to(name || description_html, 'UTF8')), 'hex') AS version,
                CASE WHEN due_at >= :now THEN 1 ELSE 5 END AS part,
                CASE WHEN due_at >= :now THEN 1 ELSE -1 END * extract(epoch FROM due_at) AS place
              FROM assignments WHERE description_html <> ''
              UNION ALL
              SELECT id, 'SYLLABUS', id, 'Syllabus', encode(sha256(convert_to(syllabus_html, 'UTF8')), 'hex'), 2, 0
              FROM courses WHERE syllabus_html <> ''
              UNION ALL
              SELECT course_id, 'ANNOUNCEMENT', id, title,
                encode(sha256(convert_to(title || body_html, 'UTF8')), 'hex'), 3, -extract(epoch FROM posted_at)
              FROM announcements WHERE body_html <> ''
              UNION ALL
              SELECT p.course_id, 'PAGE', p.id, p.title,
                encode(sha256(convert_to(p.title || p.body_html, 'UTF8')), 'hex'), 4, -(
                  SELECT max(m.position) FROM module_items i JOIN course_modules m ON m.id = i.module_id
                  WHERE m.course_id = p.course_id AND i.type = 'Page' AND i.content_id = p.canvas_id)
              FROM pages p WHERE p.body_html <> ''
              UNION ALL
              SELECT f.course_id, 'FILE', f.id, f.name,
                COALESCE(extract(epoch FROM f.stored_updated_at)::text, 'none'), 4, -(
                  SELECT max(m.position) FROM module_items i JOIN course_modules m ON m.id = i.module_id
                  WHERE m.course_id = f.course_id AND i.type = 'File' AND i.content_id = f.canvas_id)
              FROM course_files f WHERE f.storage_key IS NOT NULL
            )""";

    /** Items of current classes that the model hasn't read in their present version. */
    private static final String UNREAD = "WITH current_classes AS (" + CurrentClasses.SQL + "), " + ITEMS + """
            , unread AS (
              SELECT items.*, current_classes.user_id FROM items
              JOIN current_classes ON current_classes.id = items.course_id
              LEFT JOIN item_readings r ON r.kind = items.kind AND r.item_id = items.item_id
              WHERE r.id IS NULL OR r.version <> items.version OR r.status = 'RETRY'
            )
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    Optional<Item> nextItem() {
        return jdbc.sql(UNREAD + """
                SELECT user_id, course_id, kind, item_id, title, version FROM unread
                WHERE user_id NOT IN (SELECT user_id FROM study_settings WHERE paused)
                ORDER BY part, place NULLS LAST, title, item_id LIMIT 1
                """).param("now", now()).query(Item.class).optional();
    }

    int countUnread(UUID userId) {
        return jdbc.sql(UNREAD + "SELECT count(*) FROM unread WHERE user_id = :user")
                .param("now", now()).param("user", userId).query(Integer.class).single();
    }

    /** The files of current classes that hold no text, such as scans and videos. */
    List<String> filesWithoutText(UUID userId) {
        return jdbc.sql("WITH current_classes AS (" + CurrentClasses.SQL + """
                ) SELECT f.name FROM course_files f JOIN current_classes c ON c.id = f.course_id
                JOIN item_readings r ON r.kind = 'FILE' AND r.item_id = f.id AND r.status = 'NO_TEXT'
                WHERE c.user_id = :user ORDER BY lower(f.name), f.id
                """).param("now", now()).param("user", userId).query(String.class).list();
    }

    /** Where the item's file is kept. Empty when it is gone. */
    Optional<String> fileKey(Item item) {
        return jdbc.sql("SELECT storage_key FROM course_files WHERE id = :id AND storage_key IS NOT NULL")
                .param("id", item.itemId()).query(String.class).optional();
    }

    Optional<String> html(Item item) {
        String sql = switch (item.kind()) {
            case PAGE -> "SELECT body_html FROM pages WHERE id = :id AND body_html IS NOT NULL";
            case ANNOUNCEMENT -> "SELECT body_html FROM announcements WHERE id = :id AND body_html IS NOT NULL";
            case SYLLABUS -> "SELECT syllabus_html FROM courses WHERE id = :id AND syllabus_html IS NOT NULL";
            case ASSIGNMENT -> "SELECT description_html FROM assignments WHERE id = :id AND description_html IS NOT NULL";
            case FILE -> throw new IllegalArgumentException("Files aren't kept in the database");
        };
        return jdbc.sql(sql).param("id", item.itemId()).query(String.class).optional();
    }

    List<String> topicNames(UUID courseId) {
        return jdbc.sql("SELECT name FROM topics WHERE course_id = :course").param("course", courseId)
                .query(String.class).list();
    }

    /** Replaces what an earlier version of the item gave. Topics that are found again stay, and so do their tips. */
    @Transactional
    void save(Item item, List<FoundTopic> topics, List<FoundExam> exams) {
        Optional<UUID> reading = record(item, "DONE");
        if (reading.isEmpty()) {
            return;
        }
        forget(reading.get());
        for (FoundTopic topic : topics) {
            UUID topicId = jdbc.sql("""
                    INSERT INTO topics AS t (id, course_id, name, summary) VALUES (gen_random_uuid(), :course, :name, :summary)
                    ON CONFLICT (course_id, lower(name)) DO UPDATE SET summary = CASE
                      WHEN EXISTS (SELECT 1 FROM topic_sources s WHERE s.topic_id = t.id) THEN t.summary
                      ELSE excluded.summary END
                    RETURNING id
                    """).param("course", item.courseId()).param("name", topic.name())
                    .param("summary", topic.summary()).query(UUID.class).single();
            jdbc.sql("""
                    INSERT INTO topic_sources (topic_id, reading_id, pages) VALUES (:topic, :reading, CAST(:pages AS JSONB))
                    """).param("topic", topicId).param("reading", reading.get())
                    .param("pages", json.writeValueAsString(topic.pages())).update();
        }
        deleteTopicsWithoutSource();
    }

    @Transactional
    void saveWithoutText(Item item) {
        record(item, "NO_TEXT").ifPresent(this::forget);
        deleteTopicsWithoutSource();
    }

    /** What an earlier version gave stays until this one can be read. */
    @Transactional
    void saveFailure(Item item) {
        record(item, "FAILED");
    }

    /** Empty when the class was removed while the model was reading. */
    private Optional<UUID> record(Item item, String status) {
        return jdbc.sql("""
                INSERT INTO item_readings AS r (id, course_id, kind, item_id, version, status, attempts)
                SELECT gen_random_uuid(), id, :kind, :item, :version, :status, 1 FROM courses WHERE id = :course FOR KEY SHARE
                ON CONFLICT (kind, item_id) DO UPDATE SET version = excluded.version, status = excluded.status,
                  attempts = CASE WHEN r.version = excluded.version THEN r.attempts + 1 ELSE 1 END
                RETURNING id
                """).param("kind", item.kind().name()).param("item", item.itemId()).param("version", item.version())
                .param("status", status).param("course", item.courseId()).query(UUID.class).optional();
    }

    private void forget(UUID readingId) {
        jdbc.sql("DELETE FROM topic_sources WHERE reading_id = :id").param("id", readingId).update();
        jdbc.sql("DELETE FROM exams WHERE reading_id = :id").param("id", readingId).update();
    }

    /** Forgets what came from files, pages and other items that are no longer in Canvas. */
    @Transactional
    void forgetMissingItems() {
        jdbc.sql("WITH " + ITEMS + """
                 DELETE FROM item_readings r WHERE NOT EXISTS (
                  SELECT 1 FROM items WHERE items.kind = r.kind AND items.item_id = r.item_id)
                """).param("now", now()).update();
        deleteTopicsWithoutSource();
    }

    private void deleteTopicsWithoutSource() {
        jdbc.sql("DELETE FROM topics t WHERE NOT EXISTS (SELECT 1 FROM topic_sources s WHERE s.topic_id = t.id)")
                .update();
    }

    /** Canvas may have been read again since a failure, so failed items get another chance. */
    @EventListener
    void on(SyncFinishedEvent event) {
        jdbc.sql("""
                UPDATE item_readings SET status = 'RETRY' WHERE status = 'FAILED' AND attempts < :max
                  AND course_id IN (SELECT id FROM courses WHERE user_id = :user)
                """).param("max", MAX_ATTEMPTS).param("user", event.userId()).update();
    }

    boolean isPaused(UUID userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM study_settings WHERE user_id = :user AND paused)")
                .param("user", userId).query(Boolean.class).single();
    }

    void setPaused(UUID userId, boolean paused) {
        int saved = jdbc.sql("""
                INSERT INTO study_settings (user_id, paused) SELECT id, :paused FROM users WHERE id = :user
                ON CONFLICT (user_id) DO UPDATE SET paused = excluded.paused
                """).param("user", userId).param("paused", paused).update();
        if (saved == 0) {
            throw new AccountGoneException();
        }
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
