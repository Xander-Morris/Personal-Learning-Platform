package com.learningplatform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.transaction.TestTransaction;

import com.learningplatform.storage.FileStorage;

class CourseApiTests extends CourseTest {
    private static final String SLIDES = file("7", "Übung 1.pdf", "2026-12-14T10:00:00Z");

    @Autowired
    private FileStorage storage;

    @Test
    void listsOnlyMyCourses() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        filesNeeded(startSync(ada, "1"), course(true, "", ""));

        perform(get("/api/courses").session(ada))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].canvasId").value("1"))
                .andExpect(jsonPath("$[0].code").value("MAT 265"))
                .andExpect(jsonPath("$[0].termName").value("Spring"))
                .andExpect(jsonPath("$[0].syncedAt").isNotEmpty());
        perform(get("/api/courses").session(signUp("bob@example.com"))).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void dueSoonLeavesOutPastLaterAndUndated() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        String assignments = String.join(",",
                assignment("1", "Later this week", inDays(5)),
                assignment("2", "Tomorrow", inDays(1)),
                assignment("3", "Yesterday", inDays(-1)),
                assignment("4", "Next month", inDays(15)),
                assignment("5", "No date", null));
        filesNeeded(startSync(ada, "1"), course(true, assignments, ""));

        perform(get("/api/courses/due-soon").session(ada))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("Tomorrow", "Later this week")))
                .andExpect(jsonPath("$[0].courseCode").value("MAT 265"))
                .andExpect(jsonPath("$[0].courseId").value(courseId()));
        perform(get("/api/courses/due-soon").session(signUp("bob@example.com")))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void returnsModulesInOrder() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        filesNeeded(startSync(ada, "1"), course(true, "", SLIDES));

        perform(get("/api/courses/" + courseId()).session(ada))
                .andExpect(jsonPath("$.syllabusHtml").value("<p>Welcome</p>"))
                .andExpect(jsonPath("$.modules[*].name", contains("Week 1", "Week 2")))
                .andExpect(jsonPath("$.modules[0].items[*].title", contains("Slides", "Homework")))
                .andExpect(jsonPath("$.modules[0].items[0].contentId").value("7"))
                .andExpect(jsonPath("$.modules[1].items", hasSize(0)))
                .andExpect(jsonPath("$.pages[0].bodyHtml").value("<p>Limits</p>"))
                .andExpect(jsonPath("$.announcements[0].title").value("Hello"))
                .andExpect(jsonPath("$.files[0].stored").value(false));
    }

    @Test
    void putsUndatedAssignmentsLast() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        filesNeeded(startSync(ada, "1"), course(true, String.join(",", assignment("1", "Undated", null),
                assignment("2", "Second", inDays(2)), assignment("3", "First", inDays(1))), ""));

        perform(get("/api/courses/" + courseId()).session(ada))
                .andExpect(jsonPath("$.assignments[*].name", contains("First", "Second", "Undated")));
    }

    @Test
    void downloadsWithTheOriginalName() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        Sync sync = startSync(ada, "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides").andExpect(status().isNoContent());

        perform(get("/api/courses/" + courseId()).session(ada)).andExpect(jsonPath("$.files[0].stored").value(true));
        perform(get(filePath()).session(ada))
                .andExpect(status().isOk())
                .andExpect(content().string("slides"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("%C3%9Cbung%201.pdf")));
    }

    @Test
    void missingStoredFileIsNotFound() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        filesNeeded(startSync(ada, "1"), course(true, "", SLIDES));

        perform(get(filePath()).session(ada)).andExpect(status().isNotFound());
    }

    @Test
    void everyPathHidesOtherAccountsCourses() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides");
        MockHttpSession bob = signUp("bob@example.com");

        perform(get("/api/courses/" + courseId()).session(bob)).andExpect(status().isNotFound());
        perform(get(filePath()).session(bob)).andExpect(status().isNotFound());
        perform(delete("/api/courses/" + courseId()).session(bob).with(csrf())).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM courses", Integer.class)).isEqualTo(1);
    }

    @Test
    void removingACourseDeletesItsFiles() throws Exception {
        MockHttpSession ada = signUp("ada-remove@example.com");
        Sync sync = startSync(ada, "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides");
        String key = jdbc.queryForObject("SELECT storage_key FROM course_files", String.class);
        assertThat(storage.open(key)).isPresent();

        perform(delete("/api/courses/" + courseId()).session(ada).with(csrf())).andExpect(status().isNoContent());

        perform(get("/api/courses").session(ada)).andExpect(jsonPath("$", hasSize(0)));
        // Files go only once the change is committed. The account goes too, so the test leaves nothing behind.
        jdbc.update("DELETE FROM users");
        TestTransaction.flagForCommit();
        TestTransaction.end();
        assertThat(storage.open(key)).isEmpty();
    }

    @Test
    void removedCourseIsNotPartOfTheNextSync() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        Sync sync = startSync(ada, "1", "2");
        filesNeeded(sync, course(true, "", ""));

        perform(delete("/api/courses/" + courseId()).session(ada).with(csrf())).andExpect(status().isNoContent());

        perform(get("/api/canvas").session(ada)).andExpect(jsonPath("$.latestSync.courseIds", contains("2")));
        uploadCourse(sync, "1", course(true, "", "")).andExpect(status().isForbidden());
    }

    private String courseId() {
        return jdbc.queryForObject("SELECT id FROM courses", String.class);
    }

    private String filePath() {
        return "/api/courses/" + courseId() + "/files/"
                + jdbc.queryForObject("SELECT id FROM course_files", String.class);
    }

    private static String inDays(int days) {
        return Instant.now().plus(Duration.ofDays(days)).toString();
    }

    @Test
    void aRemovedClassStaysAwayUntilItIsSwitchedOn() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        filesNeeded(startSync(ada, "1"), course(true, "", ""));

        perform(delete("/api/courses/" + courseId()).session(ada).with(csrf())).andExpect(status().isNoContent());

        perform(get("/api/canvas").session(ada))
                .andExpect(jsonPath("$.choices[0].canvasId").value("1"))
                .andExpect(jsonPath("$.choices[0].included").value(false));
    }
}
