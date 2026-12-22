package com.learningplatform.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
    void saysWhichClassesAreCurrent() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        filesNeeded(startSync(ada, "1"), course(true, "", ""));
        jdbc.update("UPDATE courses SET ends_at = now() + INTERVAL '1 day'");
        perform(get("/api/courses").session(ada)).andExpect(jsonPath("$[0].current").value(true));

        jdbc.update("UPDATE courses SET ends_at = now() - INTERVAL '1 day'");
        perform(get("/api/courses").session(ada)).andExpect(jsonPath("$[0].current").value(false));
    }

    @Test
    void cannotRemoveAnotherAccountsCourse() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        filesNeeded(sync, course(true, "", SLIDES));
        uploadFile(sync, "7", "slides");
        MockHttpSession bob = signUp("bob@example.com");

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
