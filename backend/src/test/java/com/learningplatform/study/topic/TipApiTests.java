package com.learningplatform.study.topic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.learningplatform.canvas.SyncFinishedEvent;
import com.learningplatform.study.StudyTest;
import com.learningplatform.study.model.BadAnswerException;

class TipApiTests extends StudyTest {
    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TipMatcher matcher;

    @Test
    void matchesATipOnATopicPageAtOnce() throws Exception {
        String topic = readTopic("Limits");
        add(ada, "{\"text\": \"  I mix them up  \", \"topicId\": \"%s\"}".formatted(topic));

        tips(ada).andExpect(jsonPath("$[0].text").value("I mix them up"))
                .andExpect(jsonPath("$[0].matched").value(true))
                .andExpect(jsonPath("$[0].topics[*].name", contains("Limits")));
        perform(get("/api/topics/" + topic).session(ada)).andExpect(jsonPath("$.tips[*].text", contains("I mix them up")));
        perform(get("/api/today").session(ada))
                .andExpect(jsonPath("$.review[0].reason").value("You added a tip about this."));
    }

    @Test
    void theModelMatchesAGeneralTipBeforeReadingOn() throws Exception {
        readTopic("Limits");
        page(course(adaId, "CSE"), "Loops", "<p>x</p>");
        add(ada, "{\"text\": \"Limits are hard\"}");
        tips(ada).andExpect(jsonPath("$[0].matched").value(false));
        model.questions.clear();
        model.answer(question -> question.text().startsWith("Topics:") ? "{\"numbers\": [0, 0, 7]}" : NOTHING);

        worker.work();

        assertThat(model.questions).hasSize(2).first().satisfies(question ->
                assertThat(question.text()).isEqualTo("Topics:\n0. Limits\n\nWhat the student wrote:\nLimits are hard"));
        tips(ada).andExpect(jsonPath("$[0].matched").value(true))
                .andExpect(jsonPath("$[0].topics[*].name", contains("Limits")));
    }

    @Test
    void looksAtTheTopicsOfEveryClassInParts() throws Exception {
        UUID course = course(adaId, "CSE");
        for (int number = 0; number < 700; number++) {
            jdbc.update("INSERT INTO topics (id, course_id, name, summary) VALUES (gen_random_uuid(), ?, ?, '')",
                    course, "Topic %03d".formatted(number));
        }
        add(ada, "{\"text\": \"The last one\"}");
        model.answer(question -> question.text().contains("Topic 699") ? "{\"numbers\": [%d]}".formatted(
                question.text().lines().filter(line -> line.contains(". ")).toList().size() - 1) : "{\"numbers\": [0, 1]}");

        matcher.matchNew();

        assertThat(model.questions).hasSize(4).allSatisfy(question ->
                assertThat(question.text().lines().filter(line -> line.contains("Topic ")).count()).isLessThanOrEqualTo(300));
        assertThat(model.questions.getLast().text()).startsWith("Topics:\n0. Topic 000\n1. Topic 001\n"
                + "2. Topic 300\n3. Topic 301\n4. Topic 699\n\n");
        tips(ada).andExpect(jsonPath("$[0].topics[*].name", contains("Topic 699")));
    }

    @Test
    void keepsATipThatFitsNothingAndTriesAgainAfterTheNextSync() throws Exception {
        readTopic("Limits");
        add(ada, "{\"text\": \"Cooking\"}");
        worker.work();
        worker.work();
        tips(ada).andExpect(jsonPath("$[0].matched").value(true)).andExpect(jsonPath("$[0].topics", empty()));
        long asked = tipQuestions();
        assertThat(asked).isEqualTo(1);

        events.publishEvent(new SyncFinishedEvent(adaId));
        worker.work();
        assertThat(tipQuestions()).isEqualTo(2);
    }

    @Test
    void aBadAnswerDoesNotStopTheRest() throws Exception {
        readTopic("Limits");
        add(ada, "{\"text\": \"Cooking\"}");
        page(course(adaId, "CSE"), "Loops", "<p>x</p>");
        model.answer(question -> {
            if (question.text().startsWith("Topics:")) {
                throw new BadAnswerException("Cut off");
            }
            return topics("Loops");
        });
        worker.work();
        assertThat(strings("SELECT name FROM topics ORDER BY name")).containsExactly("Limits", "Loops");
    }

    @Test
    void aSortedTipIsNoReasonToReview() throws Exception {
        String topic = readTopic("Limits");
        String id = add(ada, "{\"text\": \"Hard\", \"topicId\": \"%s\"}".formatted(topic));

        change(ada, id, "{\"sorted\": true}").andExpect(status().isNoContent());
        tips(ada).andExpect(jsonPath("$[0].sorted").value(true));
        perform(get("/api/today").session(ada)).andExpect(jsonPath("$.review", empty()));

        change(ada, id, "{\"sorted\": false}");
        perform(get("/api/today").session(ada)).andExpect(jsonPath("$.review", hasSize(1)));
    }

    @Test
    void editsAndDeletes() throws Exception {
        String topic = readTopic("Limits");
        String placed = add(ada, "{\"text\": \"Hard\", \"topicId\": \"%s\"}".formatted(topic));
        change(ada, placed, "{\"text\": \"Very hard\"}").andExpect(status().isNoContent());
        tips(ada).andExpect(jsonPath("$[0].text").value("Very hard")).andExpect(jsonPath("$[0].matched").value(true))
                .andExpect(jsonPath("$[0].topics", hasSize(1)));

        String loose = add(ada, "{\"text\": \"Cooking\"}");
        worker.work();
        change(ada, loose, "{\"text\": \"Limits\"}");
        tips(ada).andExpect(jsonPath("$[0].matched").value(false));

        perform(delete("/api/tips/" + loose).session(ada).with(csrf())).andExpect(status().isNoContent());
        tips(ada).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void looksForTopicsAgainWhenAMatchedTipIsRewritten() throws Exception {
        readTopic("Limits");
        String id = add(ada, "{\"text\": \"Limits\"}");
        model.answer(question -> "{\"numbers\": [0]}");
        worker.work();
        tips(ada).andExpect(jsonPath("$[0].topics", hasSize(1)));

        change(ada, id, "{\"text\": \"Limits\"}");
        tips(ada).andExpect(jsonPath("$[0].topics", hasSize(1)));

        change(ada, id, "{\"text\": \"Eigenvalues\"}");
        tips(ada).andExpect(jsonPath("$[0].topics", empty())).andExpect(jsonPath("$[0].matched").value(false));
    }

    @Test
    void refusesEmptyAndLongTips() throws Exception {
        for (String text : new String[] {"", "   ", "x".repeat(501)}) {
            sendJson(post("/api/tips").session(ada), "{\"text\": \"%s\"}".formatted(text)).andExpect(status().isBadRequest());
        }
        String id = add(ada, "{\"text\": \"%s\"}".formatted("x".repeat(500)));
        change(ada, id, "{\"text\": \" \"}").andExpect(status().isBadRequest());
    }

    @Test
    void keepsAccountsApart() throws Exception {
        String topic = readTopic("Limits");
        String id = add(ada, "{\"text\": \"Hard\"}");
        MockHttpSession bob = signUp("bob@example.com");

        tips(bob).andExpect(jsonPath("$", empty()));
        change(bob, id, "{\"sorted\": true}").andExpect(status().isNotFound());
        perform(delete("/api/tips/" + id).session(bob).with(csrf())).andExpect(status().isNotFound());
        sendJson(post("/api/tips").session(bob), "{\"text\": \"Mine\", \"topicId\": \"%s\"}".formatted(topic))
                .andExpect(status().isNotFound());
        assertThat(strings("SELECT text FROM tips")).containsExactly("Hard");

        // Bob has no topics, so there is nothing to ask about.
        add(bob, "{\"text\": \"Bob's\"}");
        model.questions.clear();
        worker.work();
        assertThat(model.questions).noneSatisfy(question -> assertThat(question.text()).contains("Bob's"));
    }

    private String readTopic(String name) throws Exception {
        page(course(adaId, "MAT"), "Notes", "<p>x</p>");
        model.answer(question -> question.text().startsWith("Topics:") ? NOTHING : topics(name));
        worker.work();
        return strings("SELECT id::text FROM topics").getFirst();
    }

    private long tipQuestions() {
        return model.questions.stream().filter(question -> question.text().contains("What the student wrote:")).count();
    }

    private String add(MockHttpSession session, String json) throws Exception {
        return JsonPath.read(sendJson(post("/api/tips").session(session), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions change(MockHttpSession session, String id, String json) throws Exception {
        return sendJson(patch("/api/tips/" + id).session(session), json);
    }

    private ResultActions tips(MockHttpSession session) throws Exception {
        return perform(get("/api/tips").session(session)).andExpect(status().isOk());
    }
}
