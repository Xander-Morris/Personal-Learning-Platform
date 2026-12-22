package com.learningplatform.study.topic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.learningplatform.study.StudyTest;
import com.learningplatform.study.model.BadAnswerException;
import com.learningplatform.study.model.FakeModel.Question;
import com.learningplatform.study.model.ModelOfflineException;

class TopicApiTests extends StudyTest {
    private UUID course;

    private String topic;

    @Test
    void showsWhereATopicIsTaughtAndUsed() throws Exception {
        readNotes();
        assignment(course, "Homework 6.1", null, at(3));
        assignment(course, "Old homework 6.1", null, at(-3));
        worker.work();

        open(ada).andExpect(jsonPath("$.name").value("Limits"))
                .andExpect(jsonPath("$.courseCode").value("MAT"))
                .andExpect(jsonPath("$.summary").value("About Limits."))
                .andExpect(jsonPath("$.explanation").value(nullValue()))
                .andExpect(jsonPath("$.sources[*].title", contains("Section 6.1")))
                .andExpect(jsonPath("$.sources[0].url").exists())
                .andExpect(jsonPath("$.work[*].name", contains("Homework 6.1")));
    }

    @Test
    void writesAnExplanationOnce() throws Exception {
        readNotes();
        explain().andExpect(status().isOk()).andExpect(jsonPath("$.explanation").value("Explained 1"));
        explain().andExpect(jsonPath("$.explanation").value("Explained 1"));

        open(ada).andExpect(jsonPath("$.explanation").value("Explained 1"))
                .andExpect(jsonPath("$.explanationOutdated").value(false));
        assertThat(explanationQuestions()).singleElement()
                .satisfies(question -> assertThat(question.text()).contains("Topic: Limits", "Approaching a value"));
    }

    @Test
    void writesItAgainAfterTheMaterialOrATipChanges() throws Exception {
        readNotes();
        explain();
        jdbc.update("UPDATE pages SET body_html = '<p>Something new</p>'");
        worker.work();
        open(ada).andExpect(jsonPath("$.explanation").value("Explained 1"))
                .andExpect(jsonPath("$.explanationOutdated").value(true));
        explain().andExpect(jsonPath("$.explanation").value("Explained 2"));

        sendJson(post("/api/tips").session(ada), "{\"text\": \"One-sided ones\", \"topicId\": \"%s\"}".formatted(topic));
        explain().andExpect(jsonPath("$.explanation").value("Explained 3"));
        assertThat(explanationQuestions().getLast().text()).contains("Something new", "One-sided ones");

        jdbc.update("UPDATE tips SET sorted_at = now()");
        explain().andExpect(jsonPath("$.explanation").value("Explained 4"));
        assertThat(explanationQuestions().getLast().text()).doesNotContain("One-sided ones");
    }

    @Test
    void givesTheModelALimitedAmountOfText() throws Exception {
        readNotes();
        jdbc.update("UPDATE pages SET body_html = ?", "<p>" + "long ".repeat(5000) + "</p>");
        explain();
        assertThat(explanationQuestions().getFirst().text()).hasSizeLessThan(10_000);
    }

    @Test
    void saysWhenItCannotBeWritten() throws Exception {
        readNotes();
        model.answer(question -> {
            throw new ModelOfflineException("Off", null);
        });
        explain().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail", containsString("Ollama isn’t running")));
        model.answer(question -> {
            throw new BadAnswerException("Cut off");
        });
        explain().andExpect(status().isServiceUnavailable());
        open(ada).andExpect(status().isOk()).andExpect(jsonPath("$.explanation").value(nullValue()));
    }

    @Test
    void neverGivesTheModelScoresOrAccountDetails() throws Exception {
        readNotes();
        UUID quiz = assignment(course, "Quiz 6.1", "<p>" + "Find the value of each one. ".repeat(10) + "</p>", at(-3));
        jdbc.update("UPDATE assignments SET score = 6.25 WHERE id = ?", quiz);
        sendJson(post("/api/tips").session(ada), "{\"text\": \"Everything\"}");
        worker.work();
        explain();

        assertThat(model.questions).hasSizeGreaterThan(3).allSatisfy(question ->
                assertThat(question.system() + question.text()).doesNotContain("6.25", "ada@", "Ada", "Lovelace"));
    }

    @Test
    void hidesOtherAccountsTopics() throws Exception {
        readNotes();
        MockHttpSession bob = signUp("bob@example.com");
        open(bob).andExpect(status().isNotFound());
        sendJson(post("/api/topics/" + topic + "/explanation").session(bob), "{}").andExpect(status().isNotFound());
        assertThat(explanationQuestions()).isEmpty();
    }

    private void readNotes() throws Exception {
        course = course(adaId, "MAT");
        page(course, "Section 6.1", "<p>Approaching a value</p>");
        model.answer(this::answer);
        worker.work();
        topic = strings("SELECT id::text FROM topics").getFirst();
    }

    private String answer(Question question) {
        return question.text().startsWith("Topic: ")
                ? "{\"text\": \"Explained %d\"}".formatted(explanationQuestions().size())
                : topics("Limits").replace("\"matches\"", "\"exams\": [], \"numbers\": [], \"matches\"");
    }

    private List<Question> explanationQuestions() {
        return model.questions.stream().filter(question -> question.text().startsWith("Topic: ")).toList();
    }

    private ResultActions open(MockHttpSession session) throws Exception {
        return perform(get("/api/topics/" + topic).session(session));
    }

    private ResultActions explain() throws Exception {
        return perform(post("/api/topics/" + topic + "/explanation").session(ada).with(csrf()));
    }
}
