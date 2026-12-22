package com.learningplatform.canvas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.ResultActions;

import com.learningplatform.ApiTest;

@RecordApplicationEvents
class CanvasSyncApiTests extends ApiTest {
    private static final String PROGRESS = """
            {"currentStep": "Reading Calculus", "filesTotal": 4, "filesDone": 1}
            """;

    @Test
    void hasNoConnectionBeforeTheFirstSync() throws Exception {
        perform(get("/api/canvas").session(signUp("ada@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value(nullValue()))
                .andExpect(jsonPath("$.latestSync").value(nullValue()));
    }

    @Test
    void startsSyncAndStoresOnlyTheTokenHash() throws Exception {
        MockHttpSession session = signUp("ada@example.com");

        Sync sync = startSync(session, "1", "2");

        assertThat(sync.token()).hasSizeGreaterThanOrEqualTo(43);
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM canvas_syncs");
        assertThat(row.values()).noneMatch(value -> String.valueOf(value).contains(sync.token()));
        perform(get("/api/canvas").session(session))
                .andExpect(jsonPath("$.origin").value(CANVAS))
                .andExpect(jsonPath("$.latestSync.id").value(sync.id()))
                .andExpect(jsonPath("$.latestSync.status").value("RUNNING"))
                .andExpect(jsonPath("$.latestSync.courseIds", contains("1", "2")))
                .andExpect(jsonPath("$.latestSync.coursesTotal").value(2));
    }

    @Test
    void reportsProgressAndTheResult() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        Sync sync = startSync(session, "1");

        progress(sync).andExpect(status().isNoContent());
        perform(get("/api/canvas/syncs/" + sync.id()).session(session))
                .andExpect(jsonPath("$.currentStep").value("Reading Calculus"))
                .andExpect(jsonPath("$.filesTotal").value(4))
                .andExpect(jsonPath("$.filesDone").value(1));

        finish(sync, "DONE").andExpect(status().isNoContent());
        perform(get("/api/canvas/syncs/" + sync.id()).session(session))
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.finishedAt").isNotEmpty())
                .andExpect(jsonPath("$.skipped[0].courseName").value("Calculus"))
                .andExpect(jsonPath("$.skipped[0].part").value("Old exam.pdf"))
                .andExpect(jsonPath("$.skipped[0].reason").value("Locked in Canvas"));
    }

    @Test
    void startingAgainReplacesTheRunningSync() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        Sync first = startSync(session, "1");
        Sync second = startSync(session, "1");

        progress(first).andExpect(status().isUnauthorized());
        progress(second).andExpect(status().isNoContent());
        perform(get("/api/canvas/syncs/" + first.id()).session(session))
                .andExpect(jsonPath("$.status").value("REPLACED"));
    }

    @Test
    void oneAccountsSyncDoesNotReplaceAnothers() throws Exception {
        Sync adas = startSync(signUp("ada@example.com"), "1");
        startSync(signUp("bob@example.com"), "1");

        progress(adas).andExpect(status().isNoContent());
    }

    @Test
    void expiredTokenIsRefused() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        Sync sync = startSync(session, "1");
        entityManager.flush();
        jdbc.update("UPDATE canvas_syncs SET expires_at = now() - interval '1 second'");

        progress(sync).andExpect(status().isUnauthorized());
        perform(get("/api/canvas/syncs/" + sync.id()).session(session))
                .andExpect(jsonPath("$.status").value("EXPIRED"));
    }

    @Test
    void finishedTokenIsRefused() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");
        finish(sync, "LOGGED_OUT").andExpect(status().isNoContent());

        progress(sync).andExpect(status().isUnauthorized());
    }

    @Test
    void sessionCannotUseUploadPaths() throws Exception {
        MockHttpSession session = signUp("ada@example.com");
        startSync(session, "1");

        sendJson(put("/api/canvas/uploads/progress").session(session), PROGRESS)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenCannotUseOtherPaths() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");

        perform(get("/api/users/me").header("Authorization", "Bearer " + sync.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cannotReadAnotherAccountsSync() throws Exception {
        Sync sync = startSync(signUp("ada@example.com"), "1");

        perform(get("/api/canvas/syncs/" + sync.id()).session(signUp("bob@example.com")))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://canvas.example.edu", "https://canvas.example.edu/courses", "javascript:alert(1)", ""})
    void rejectsNonHttpsOrigin(String origin) throws Exception {
        start(signUp("ada@example.com"), origin, "\"1\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.canvasOrigin").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"../1\"", "null"})
    void rejectsEmptyOrInvalidCourseList(String courseIds) throws Exception {
        start(signUp("ada@example.com"), CANVAS, courseIds).andExpect(status().isBadRequest());
    }

    @Test
    void cannotFinishAsStillRunning() throws Exception {
        finish(startSync(signUp("ada@example.com"), "1"), "RUNNING").andExpect(status().isBadRequest());
    }

    private ResultActions start(MockHttpSession session, String origin,
            String courseIds) throws Exception {
        return sendJson(post("/api/canvas/syncs").session(session), """
                {"canvasOrigin": "%s", "courseIds": [%s]}
                """.formatted(origin, courseIds));
    }

    private ResultActions progress(Sync sync) throws Exception {
        return upload(sync, put("/api/canvas/uploads/progress"), PROGRESS);
    }

    private ResultActions finish(Sync sync, String outcome) throws Exception {
        return upload(sync, post("/api/canvas/uploads/finish"), """
                {"outcome": "%s", "skipped": [
                  {"courseName": "Calculus", "part": "Old exam.pdf", "reason": "Locked in Canvas"}]}
                """.formatted(outcome));
    }

    @Test
    void remembersWhichClassesWereSwitchedOnOrOff() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");

        choose(ada, "1", false).andExpect(status().isNoContent());
        choose(ada, "1", true).andExpect(status().isNoContent());

        perform(get("/api/canvas").session(ada))
                .andExpect(jsonPath("$.choices.length()").value(1))
                .andExpect(jsonPath("$.choices[0].canvasOrigin").value(CANVAS))
                .andExpect(jsonPath("$.choices[0].canvasId").value("1"))
                .andExpect(jsonPath("$.choices[0].included").value(true));
        perform(get("/api/canvas").session(signUp("bob@example.com")))
                .andExpect(jsonPath("$.choices.length()").value(0));
    }

    @Test
    void refusesAChoiceForSomethingThatIsNotAClass() throws Exception {
        choose(signUp("ada@example.com"), "abc", true).andExpect(status().isBadRequest());
    }

    @Test
    void switchingAClassOnWakesTheReader(ApplicationEvents events) throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        choose(ada, "1", false);
        assertThat(events.stream(ClassSwitchedOnEvent.class)).isEmpty();
        choose(ada, "1", true);
        assertThat(events.stream(ClassSwitchedOnEvent.class)).hasSize(1);
    }

    private ResultActions choose(MockHttpSession session, String canvasId, boolean included) throws Exception {
        return sendJson(put("/api/canvas/choices/" + canvasId).session(session), """
                {"canvasOrigin": "%s", "included": %s}
                """.formatted(CANVAS, included));
    }

    @Test
    void remembersThatTheCanvasCardIsHidden() throws Exception {
        MockHttpSession ada = signUp("ada@example.com");
        perform(get("/api/canvas").session(ada)).andExpect(jsonPath("$.cardHidden").value(false));

        sendJson(put("/api/canvas/card").session(ada), "{\"hidden\": true}").andExpect(status().isNoContent());

        perform(get("/api/canvas").session(ada)).andExpect(jsonPath("$.cardHidden").value(true));
        perform(get("/api/canvas").session(signUp("bob@example.com"))).andExpect(jsonPath("$.cardHidden").value(false));
    }
}
