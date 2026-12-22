package com.learningplatform.study.today;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.learningplatform.study.StudyTest;

class TodayApiTests extends StudyTest {

    @Test
    void combinesDeadlinesScoresAndTopics() throws Exception {
        UUID course = course(adaId, "MAT 265");
        UUID slides = page(course, "Limits slides", "<p>x</p>");
        UUID recent = page(course, "Series slides", "<p>x</p>");
        UUID old = assignment(course, "Quiz 1", null, at(-28));
        UUID news = assignment(course, "Lab", null, at(-3));
        UUID next = assignment(course, "Homework", "<a href=\"%s/pages/Series-slides\">Read</a>".formatted(CANVAS), at(2));
        jdbc.update("UPDATE pages SET url = ? WHERE id = ?", CANVAS + "/pages/Series-slides", recent);
        jdbc.update("UPDATE assignments SET score = 6, submitted_at = now() WHERE id = ?", old);
        module(course, "Week 1", 1, slides, old);
        module(course, "Week 9", 9, recent, news);
        model.answer(question -> question.text().startsWith("Limits") ? topics("Limits") : topics("Series"));
        worker.work();

        today(ada).andExpect(jsonPath("$.hasCurrentClasses").value(true))
                .andExpect(jsonPath("$.updatedAt").exists())
                .andExpect(jsonPath("$.doNext", hasSize(1)))
                .andExpect(jsonPath("$.doNext[0].assignmentId").value(next.toString()))
                .andExpect(jsonPath("$.doNext[0].courseCode").value("MAT 265"))
                .andExpect(jsonPath("$.doNext[0].topics[*].name", contains("Series")))
                .andExpect(jsonPath("$.doNext[0].startWith.title").value("Series slides"))
                .andExpect(jsonPath("$.doNext[0].startWith.pages", contains(1)))
                .andExpect(jsonPath("$.learn[*].reason", contains("New this week, and Homework uses it.")))
                .andExpect(jsonPath("$.review[*].name", contains("Limits")))
                .andExpect(jsonPath("$.review[*].reason", contains("You scored 6/10 on Quiz 1.")));
    }

    @Test
    void worksBeforeAnythingIsRead() throws Exception {
        assignment(course(adaId, "MAT"), "Homework", "<p>x</p>", at(2));
        today(ada).andExpect(jsonPath("$.doNext[*].name", contains("Homework")))
                .andExpect(jsonPath("$.doNext[0].topics", empty()))
                .andExpect(jsonPath("$.learn", empty())).andExpect(jsonPath("$.review", empty()));
    }

    @Test
    void saysWhenNoClassIsRunning() throws Exception {
        assignment(course(adaId, "MAT"), "Homework", null, at(2));
        jdbc.update("UPDATE courses SET ends_at = ?", at(-1));
        today(ada).andExpect(jsonPath("$.hasCurrentClasses").value(false))
                .andExpect(jsonPath("$.doNext", empty()));
    }

    @Test
    void hidesAndBringsBackWork() throws Exception {
        UUID homework = assignment(course(adaId, "MAT"), "Homework", null, at(2));
        String id = dismiss(ada, "{\"assignmentId\": \"%s\"}".formatted(homework));
        today(ada).andExpect(jsonPath("$.doNext", empty()));

        perform(delete("/api/today/dismissals/" + id).session(ada).with(csrf())).andExpect(status().isNoContent());
        today(ada).andExpect(jsonPath("$.doNext", hasSize(1)));
    }

    @Test
    void hidesATopicUntilThereIsANewReason() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "6.1", "<p>x</p>");
        UUID quiz = assignment(course, "Quiz 6.1", null, at(-28));
        jdbc.update("UPDATE assignments SET score = 6 WHERE id = ?", quiz);
        model.answer(question -> topics("Limits"));
        worker.work();
        today(ada).andExpect(jsonPath("$.review", hasSize(1)));

        String topic = strings("SELECT id::text FROM topics").getFirst();
        dismiss(ada, "{\"topicId\": \"%s\"}".formatted(topic));
        today(ada).andExpect(jsonPath("$.review", empty()));

        assignment(course, "Homework 6.1", null, at(3));
        worker.work();
        today(ada).andExpect(jsonPath("$.review[0].reason", startsWith("You scored 6/10 on Quiz 6.1. Homework 6.1 uses this")));
        dismiss(ada, "{\"topicId\": \"%s\"}".formatted(topic));
        today(ada).andExpect(jsonPath("$.review", empty()));
    }

    @Test
    void keepsAccountsApart() throws Exception {
        MockHttpSession bob = signUp("bob@example.com");
        UUID course = course(adaId, "MAT");
        UUID homework = assignment(course, "Homework", null, at(2));
        page(course, "Notes", "<p>x</p>");
        model.answer(question -> topics("Limits"));
        worker.work();
        String topic = strings("SELECT id::text FROM topics").getFirst();
        String id = dismiss(ada, "{\"assignmentId\": \"%s\"}".formatted(homework));

        today(bob).andExpect(jsonPath("$.hasCurrentClasses").value(false)).andExpect(jsonPath("$.doNext", empty()));
        sendJson(post("/api/today/dismissals").session(bob), "{\"topicId\": \"%s\"}".formatted(topic))
                .andExpect(status().isNotFound());
        sendJson(post("/api/today/dismissals").session(bob), "{\"assignmentId\": \"%s\"}".formatted(homework))
                .andExpect(status().isNotFound());
        perform(delete("/api/today/dismissals/" + id).session(bob).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void dismissesExactlyOneThing() throws Exception {
        sendJson(post("/api/today/dismissals").session(ada), "{}").andExpect(status().isBadRequest());
        sendJson(post("/api/today/dismissals").session(ada), "{\"topicId\": \"%1$s\", \"assignmentId\": \"%1$s\"}"
                .formatted(UUID.randomUUID())).andExpect(status().isBadRequest());
    }

    private ResultActions today(MockHttpSession session) throws Exception {
        return perform(get("/api/today").session(session)).andExpect(status().isOk());
    }

    private String dismiss(MockHttpSession session, String json) throws Exception {
        return JsonPath.read(sendJson(post("/api/today/dismissals").session(session), json)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }
}
