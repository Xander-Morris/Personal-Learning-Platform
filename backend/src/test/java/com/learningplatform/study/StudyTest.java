package com.learningplatform.study;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;

import com.learningplatform.ApiTest;
import com.learningplatform.storage.FileStorage;
import com.learningplatform.study.map.ReadingWorker;
import com.learningplatform.study.model.FakeModel;

/** Puts classes straight into the database, and answers in place of the local model. */
@Import(StudyTest.Model.class)
public abstract class StudyTest extends ApiTest {
    protected static final String NOTHING = "{\"topics\": [], \"exams\": [], \"matches\": [], \"numbers\": [], \"text\": \"\"}";

    @TestConfiguration
    static class Model {
        @Bean
        @Primary
        FakeModel fakeModel() {
            return new FakeModel(question -> NOTHING);
        }
    }

    @Autowired
    protected FakeModel model;

    @Autowired
    protected ReadingWorker worker;

    @Autowired
    protected FileStorage storage;

    protected MockHttpSession ada;
    protected UUID adaId;

    @BeforeEach
    void signUpAda() throws Exception {
        model.questions.clear();
        model.answer(question -> NOTHING);
        ada = signUp("ada@example.com");
        adaId = userId("ada@example.com");
    }

    protected UUID userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
    }

    /** A class that runs from a month ago until in two months. */
    protected UUID course(UUID userId, String code) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO courses (id, user_id, canvas_origin, canvas_id, name, code, canvas_url, synced_at, starts_at, ends_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, now(), ?, ?)
                """, id, userId, CANVAS, code, "Class " + code, code, CANVAS + "/courses/1", at(-30), at(60));
        return id;
    }

    protected UUID assignment(UUID courseId, String name, String html, Timestamp dueAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO assignments (id, course_id, canvas_id, name, description_html, due_at, points, url)
                VALUES (?, ?, ?, ?, ?, ?, 10, ?)
                """, id, courseId, id.toString(), name, html, dueAt, CANVAS + "/a/" + name.replace(' ', '-'));
        return id;
    }

    protected UUID page(UUID courseId, String title, String html) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO pages (id, course_id, canvas_id, title, body_html, url) VALUES (?, ?, ?, ?, ?, ?)",
                id, courseId, id.toString(), title, html, CANVAS + "/p/" + title.replace(' ', '-'));
        return id;
    }

    protected UUID announcement(UUID courseId, String title, String html, Timestamp postedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO announcements (id, course_id, canvas_id, title, body_html, posted_at, url)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, courseId, id.toString(), title, html, postedAt, CANVAS + "/n");
        return id;
    }

    /** A Word file with this text. Without text, only its details are there. */
    protected UUID file(UUID courseId, String name, String text) throws IOException {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO course_files (id, course_id, canvas_id, name, size, url) VALUES (?, ?, ?, ?, 1, ?)
                """, id, courseId, id.toString(), name, CANVAS + "/f/" + name.replace(' ', '-'));
        if (text != null) {
            store(id, text, at(-20));
        }
        return id;
    }

    protected void store(UUID fileId, String text, Timestamp version) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (XWPFDocument document = new XWPFDocument()) {
            document.createParagraph().createRun().setText(text);
            document.write(bytes);
        }
        String key = "study-tests/" + fileId;
        storage.save(key, new ByteArrayInputStream(bytes.toByteArray()), 1_000_000);
        jdbc.update("UPDATE course_files SET storage_key = ?, stored_updated_at = ? WHERE id = ?", key, version, fileId);
    }

    /** Items are "File", "Page" or "Assignment" rows, in order. */
    protected UUID module(UUID courseId, String name, int position, UUID... items) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO course_modules (id, course_id, canvas_id, name, position) VALUES (?, ?, ?, ?, ?)",
                id, courseId, id.toString(), name, position);
        for (UUID item : items) {
            jdbc.update("""
                    INSERT INTO module_items (id, module_id, canvas_id, title, type, content_id, position, indent)
                    SELECT gen_random_uuid(), ?, ?, 'Item', kind, ?, 1, 0 FROM (
                      SELECT 'File' AS kind FROM course_files WHERE id = ? UNION ALL
                      SELECT 'Page' FROM pages WHERE id = ? UNION ALL
                      SELECT 'Assignment' FROM assignments WHERE id = ?) found
                    """, id, item.toString(), item.toString(), item, item, item);
        }
        return id;
    }

    protected static Timestamp at(int days) {
        return Timestamp.from(Instant.now().plus(Duration.ofDays(days)));
    }

    protected List<String> strings(String sql, Object... values) {
        return jdbc.queryForList(sql, String.class, values);
    }

    protected static String topics(String... names) {
        return "{\"matches\": [], \"topics\": [" + String.join(",", List.of(names).stream().map(name -> """
                {"name": "%s", "kind": "concept", "summary": "About %s.", "pages": [1]}
                """.formatted(name, name)).toList()) + "]}";
    }
}
