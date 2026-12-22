package com.learningplatform.study.map;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.learningplatform.canvas.SyncFinishedEvent;
import com.learningplatform.study.CurrentClasses;
import com.learningplatform.study.map.AssignmentLinker.Material;
import com.learningplatform.study.map.AssignmentLinker.Topic;
import com.learningplatform.study.map.AssignmentLinker.Work;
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
    void save(Item item, List<FoundTopic> topics, List<DatedExam> exams) {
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
        for (DatedExam exam : exams) {
            jdbc.sql("""
                    INSERT INTO exams (id, reading_id, name, exam_date, sentence)
                    VALUES (gen_random_uuid(), :reading, :name, :date, :sentence)
                    """).param("reading", reading.get()).param("name", exam.name()).param("date", exam.date())
                    .param("sentence", exam.sentence()).update();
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

    /** The first and last moment of a class. Without dates of its own, two weeks around its first and last deadline. */
    record Term(Timestamp startsAt, Timestamp endsAt) {}

    Term term(UUID courseId) {
        return jdbc.sql("""
                SELECT COALESCE(c.starts_at, min(a.due_at) - INTERVAL '14 days') AS starts_at,
                  COALESCE(c.ends_at, max(a.due_at) + INTERVAL '14 days') AS ends_at
                FROM courses c LEFT JOIN assignments a ON a.course_id = c.id WHERE c.id = :course GROUP BY c.id
                """).param("course", courseId).query(Term.class).optional().orElse(new Term(null, null));
    }

    /** Current classes in which everything has been read, of people who haven't paused reading. */
    List<UUID> finishedCourses() {
        return jdbc.sql(UNREAD + """
                SELECT id FROM current_classes WHERE id NOT IN (SELECT course_id FROM unread)
                  AND user_id NOT IN (SELECT user_id FROM study_settings WHERE paused) ORDER BY id
                """).param("now", now()).query(UUID.class).list();
    }

    record Assignment(UUID id, Work work, String linkedVersion) {}

    private record ModuleOf(UUID itemId, UUID moduleId) {}

    private record TopicOf(UUID itemId, UUID id, String name) {}

    private Map<UUID, Set<UUID>> modules(UUID courseId) {
        // Canvas lists quizzes and discussions under IDs of their own, so those are found by their title.
        return jdbc.sql("""
                WITH listed AS (
                  SELECT i.type, i.content_id, i.title, m.id AS module_id FROM module_items i
                  JOIN course_modules m ON m.id = i.module_id WHERE m.course_id = :course
                )
                SELECT f.id AS item_id, l.module_id FROM course_files f JOIN listed l
                  ON l.type = 'File' AND l.content_id = f.canvas_id WHERE f.course_id = :course
                UNION SELECT p.id, l.module_id FROM pages p JOIN listed l
                  ON l.type = 'Page' AND l.content_id = p.canvas_id WHERE p.course_id = :course
                UNION SELECT a.id, l.module_id FROM assignments a JOIN listed l
                  ON l.type = 'Assignment' AND l.content_id = a.canvas_id
                  OR l.type IN ('Quiz', 'Discussion') AND l.title = a.name WHERE a.course_id = :course
                """).param("course", courseId).query(ModuleOf.class).stream()
                .collect(Collectors.groupingBy(ModuleOf::itemId,
                        Collectors.mapping(ModuleOf::moduleId, Collectors.toCollection(TreeSet::new))));
    }

    List<Assignment> assignments(UUID courseId) {
        Map<UUID, Set<UUID>> modules = modules(courseId);
        return jdbc.sql("""
                SELECT id, name, description_html, linked_version FROM assignments WHERE course_id = :course
                ORDER BY due_at DESC NULLS LAST, name, id
                """).param("course", courseId).query((row, number) -> {
                    UUID id = row.getObject("id", UUID.class);
                    return new Assignment(id, new Work(row.getString("name"), row.getString("description_html"),
                            modules.getOrDefault(id, Set.of())), row.getString("linked_version"));
                }).list();
    }

    /** The files and pages of a class, in a fixed order. */
    List<Material> materials(UUID courseId) {
        Map<UUID, Set<UUID>> modules = modules(courseId);
        Map<UUID, List<Topic>> topics = jdbc.sql("""
                SELECT r.item_id, t.id, t.name FROM topics t JOIN topic_sources s ON s.topic_id = t.id
                JOIN item_readings r ON r.id = s.reading_id WHERE t.course_id = :course ORDER BY t.name
                """).param("course", courseId).query(TopicOf.class).stream()
                .collect(Collectors.groupingBy(TopicOf::itemId,
                        Collectors.mapping(topic -> new Topic(topic.id(), topic.name()), Collectors.toList())));
        return jdbc.sql("""
                SELECT id, url, name AS title FROM course_files WHERE course_id = :course
                UNION ALL SELECT id, url, title FROM pages WHERE course_id = :course ORDER BY title, id
                """).param("course", courseId).query((row, number) -> {
                    UUID id = row.getObject("id", UUID.class);
                    return new Material(row.getString("url"), row.getString("title"),
                            modules.getOrDefault(id, Set.of()), topics.getOrDefault(id, List.of()));
                }).list();
    }

    @Transactional
    void saveLinks(UUID assignmentId, List<UUID> topicIds, String version) {
        int updated = jdbc.sql("UPDATE assignments SET linked_version = :version WHERE id = :id")
                .param("version", version).param("id", assignmentId).update();
        jdbc.sql("DELETE FROM assignment_topics WHERE assignment_id = :id").param("id", assignmentId).update();
        if (updated > 0 && !topicIds.isEmpty()) {
            jdbc.sql("INSERT INTO assignment_topics (assignment_id, topic_id) SELECT :id, id FROM topics WHERE id IN (:topics)")
                    .param("id", assignmentId).param("topics", topicIds).update();
        }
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
