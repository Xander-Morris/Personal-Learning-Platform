package com.learningplatform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.transaction.TestTransaction;

import com.learningplatform.storage.FileStorage;

class CourseImportApiTests extends CourseTest {
    private static final String MONDAY = "2026-12-14T10:00:00Z";
    private static final String TUESDAY = "2026-12-15T10:00:00Z";
    private static final String SLIDES = file("7", "Slides.pdf", MONDAY);

    @Autowired
    private FileStorage storage;

    @Test
    void importsACourse() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        Sync sync = startSync(session, "1", "2");

        assertThat(filesNeeded(sync, course(true, assignment("5", "Homework", MONDAY), SLIDES))).containsExactly("7");

        assertThat(jdbc.queryForMap("SELECT * FROM courses"))
                .containsEntry("canvas_id", "1").containsEntry("canvas_origin", CANVAS)
                .containsEntry("code", "MAT 265").containsEntry("syllabus_html", "<p>Welcome</p>");
        assertThat(column("SELECT title FROM module_items ORDER BY position")).containsExactly("Slides", "Homework");
        assertThat(column("SELECT url FROM module_items ORDER BY position"))
                .containsExactly(null, "https://canvas.example.edu/b");
        assertThat(column("SELECT name FROM assignments")).containsExactly("Homework");
        assertThat(column("SELECT body_html FROM pages")).containsExactly("<p>Limits</p>");
        // PostgreSQL can't store the NUL character that was in this title.
        assertThat(column("SELECT title FROM announcements")).containsExactly("Hello");
        perform(get("/api/canvas/syncs/" + sync.id()).session(session))
                .andExpect(jsonPath("$.coursesDone").value(1));
    }

    @Test
    void repeatingAnUploadCreatesNoCopies() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        Sync sync = startSync(session, "1");
        filesNeeded(sync, course(true, assignment("5", "Homework", MONDAY), SLIDES));

        filesNeeded(sync, course(true, assignment("5", "Homework, revised", MONDAY), SLIDES));

        for (String table : List.of("courses", "assignments", "pages", "announcements", "course_files")) {
            assertThat(count(table)).as(table).isEqualTo(1);
        }
        assertThat(count("course_modules")).isEqualTo(2);
        assertThat(count("module_items")).isEqualTo(2);
        assertThat(column("SELECT name FROM assignments")).containsExactly("Homework, revised");
        perform(get("/api/canvas/syncs/" + sync.id()).session(session))
                .andExpect(jsonPath("$.coursesDone").value(1));
    }

    @Test
    void completeSectionRemovesMissingItems() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, assignment("5", "Old", null) + "," + assignment("6", "Kept", null), SLIDES));

        filesNeeded(sync, course(true, assignment("6", "Kept", null), ""));

        assertThat(column("SELECT name FROM assignments")).containsExactly("Kept");
        assertThat(count("course_files")).isZero();
    }

    @Test
    void incompleteSectionRemovesNothing() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, assignment("5", "Homework", null), SLIDES));

        filesNeeded(sync, course(false, "", ""));

        assertThat(count("assignments")).isEqualTo(1);
        assertThat(count("course_files")).isEqualTo(1);
    }

    @Test
    void hiddenTextKeepsTheEarlierCopy() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        String full = course(true, assignment("5", "Homework", null).replace("null, \"dueAt\"", "\"<p>Solve</p>\", \"dueAt\""), "");
        filesNeeded(sync, full);

        filesNeeded(sync, full.replace("\"<p>Limits</p>\"", "null").replace("\"<p>Solve</p>\"", "null")
                .replace("\"<p>Welcome</p><script>alert(1)</script>\"", "null"));

        assertThat(column("SELECT body_html FROM pages")).containsExactly("<p>Limits</p>");
        assertThat(column("SELECT description_html FROM assignments")).containsExactly("<p>Solve</p>");
        assertThat(column("SELECT syllabus_html FROM courses")).containsExactly("<p>Welcome</p>");

        filesNeeded(sync, full.replace("<p>Limits</p>", ""));
        assertThat(column("SELECT body_html FROM pages")).containsExactly("");
    }

    @Test
    void partlyReadModuleKeepsItsItems() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        String full = course(true, "", "");
        filesNeeded(sync, full);

        String partial = full.replace("\"itemsComplete\": true", "\"itemsComplete\": false")
                .replaceAll("(?s)\"canvasId\": \"102\".*?\"indent\": 1},", "\"canvasId\": \"103\", \"title\": \"New\","
                        + "\"type\": \"Quiz\", \"position\": 3, \"indent\": 0},");
        filesNeeded(sync, partial);

        assertThat(column("SELECT title FROM module_items ORDER BY position")).containsExactly("Slides", "Homework");
    }

    @Test
    void sameFileTwiceIsStoredOnce() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");

        assertThat(filesNeeded(sync, course(true, "", SLIDES + "," + SLIDES))).containsExactly("7");

        assertThat(count("course_files")).isEqualTo(1);
    }

    @Test
    void asksOnlyForNewOrChangedFiles() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides").andExpect(status().isNoContent());

        assertThat(filesNeeded(sync, course(true, "", SLIDES + "," + file("8", "New.pdf", MONDAY))))
                .containsExactly("8");
        assertThat(filesNeeded(sync, course(true, "", file("7", "Slides.pdf", TUESDAY)))).containsExactly("7");
    }

    @Test
    void interruptedFileIsAskedForAgain() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        Sync first = startSync(session, "1");
        filesNeeded(first, course(true, "", SLIDES));
        uploadFile(first, "7", "x".repeat(1001)).andExpect(status().is(413));

        assertThat(filesNeeded(startSync(session, "1"), course(true, "", SLIDES))).containsExactly("7");
    }

    @Test
    void asksAgainWhenTheStoredCopyIsGone() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides");
        storage.deleteAll(storageKey());

        assertThat(filesNeeded(sync, course(true, "", SLIDES))).containsExactly("7");
    }

    @Test
    void refusesCourseOutsideTheSync() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "2");

        uploadCourse(sync, "1", course(true, "", SLIDES)).andExpect(status().isForbidden());
        uploadFile(sync, "7", "slides").andExpect(status().isForbidden());
    }

    @Test
    void refusesUnknownFile() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, "", SLIDES));

        uploadFile(sync, "99", "slides").andExpect(status().isNotFound());
    }

    @Test
    void sameCanvasCourseInTwoAccountsStaysSeparate() throws Exception {
        Sync adas = startSync(signUp("ada@example.com"), "1");
        Sync bobs = startSync(signUp("bob@example.com"), "1");
        filesNeeded(adas, course(true, assignment("5", "Homework", null), SLIDES));
        uploadFile(adas, "7", "slides");

        assertThat(filesNeeded(bobs, course(true, "", SLIDES))).containsExactly("7");

        assertThat(count("courses")).isEqualTo(2);
        assertThat(count("assignments")).isEqualTo(1);
    }

    @Test
    void deletingTheAccountDeletesStoredFiles() throws Exception {
        MockHttpSession session = signUp("ada-files@example.com");
        Sync sync = startSync(session, "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides");
        String key = storageKey();
        assertThat(storage.open(key)).isPresent();

        sendJson(delete("/api/users/me").session(session), """
                {"password": "correct horse"}
                """).andExpect(status().isNoContent());
        assertThat(storage.open(key)).as("kept until the deletion is certain").isPresent();
        // The account was created in this transaction too, so committing leaves nothing behind.
        TestTransaction.flagForCommit();
        TestTransaction.end();

        assertThat(storage.open(key)).isEmpty();
    }

    private String storageKey() {
        return jdbc.queryForObject("SELECT storage_key FROM course_files", String.class);
    }

    private List<String> column(String sql) {
        return jdbc.queryForList(sql, String.class);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    @Test
    void savesScoresAndTermDatesAndUpdatesThem() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        String first = course(true, assignment("5", "Quiz 2", MONDAY), "")
                .replace("\"points\": 10.5", "\"points\": 10, \"missing\": true")
                .replace("\"termName\"", "\"startsAt\": \"" + MONDAY + "\", \"endsAt\": \"" + TUESDAY + "\", \"termName\"");
        filesNeeded(sync, first);

        assertThat(jdbc.queryForMap("SELECT * FROM assignments"))
                .containsEntry("score", null).containsEntry("missing", true).containsEntry("excused", false);
        assertThat(column("SELECT to_char(starts_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') FROM courses"))
                .containsExactly("2026-12-14");
        assertThat(column("SELECT to_char(ends_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') FROM courses"))
                .containsExactly("2026-12-15");

        filesNeeded(sync, first.replace("\"missing\": true", "\"score\": 6, \"submittedAt\": \"" + MONDAY + "\""));

        assertThat(jdbc.queryForMap("SELECT * FROM assignments"))
                .containsEntry("score", 6.0).containsEntry("missing", false)
                .extractingByKey("submitted_at").isNotNull();
    }
}
