package com.learningplatform.study.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Stands in for Ollama. It answers with JSON text, and remembers what it was asked. */
public class FakeModel implements LocalModel {
    public record Question(String system, String text) {}

    public final List<Question> questions = new ArrayList<>();
    private final JsonMapper json = new JsonMapper();
    private Function<Question, String> answers;

    public FakeModel(Function<Question, String> answers) {
        this.answers = answers;
    }

    public void answer(Function<Question, String> answers) {
        this.answers = answers;
    }

    @Override
    public JsonNode ask(String system, String text, Map<String, Object> schema) {
        Question question = new Question(system, text);
        questions.add(question);
        return json.readTree(answers.apply(question));
    }
}
