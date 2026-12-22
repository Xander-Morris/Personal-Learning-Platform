package com.learningplatform.study.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class TopicMatcherTests {

    @Test
    void recognisesTheSameNameWithoutAsking() {
        var model = new FakeModel(question -> "{}");

        assertThat(match(model, List.of("Eigenvalues", "Gram-Schmidt Process", "Class"),
                List.of("eigenvalue", "Gram Schmidt process", "Classes")))
                .containsOnly(entry("eigenvalue", "Eigenvalues"), entry("Gram Schmidt process", "Gram-Schmidt Process"),
                        entry("Classes", "Class"));
        assertThat(model.questions).isEmpty();
    }

    @Test
    void ignoresTheOrderAroundAnd() {
        var model = new FakeModel(question -> "{}");

        assertThat(match(model, List.of("Validation and Verification", "Matrix of a Map"),
                List.of("Verification & validation")))
                .containsOnly(entry("Verification & validation", "Validation and Verification"));
        assertThat(model.questions).isEmpty();
    }

    @Test
    void doesNotAskWhenThereIsNothingToCompareWith() {
        var model = new FakeModel(question -> "{}");

        assertThat(match(model, List.of(), List.of("Matrix powers", "Matrix Powers")))
                .containsOnly(entry("Matrix powers", "Matrix Powers"), entry("Matrix Powers", "Matrix Powers"));
        assertThat(model.questions).isEmpty();
    }

    @Test
    void asksWhetherOtherNamesMeanTheSame() {
        var model = new FakeModel(question -> """
                {"matches": [{"new": 0, "sameAs": 1}, {"new": 1, "sameAs": -1}, {"new": 2, "sameAs": 7},
                             {"new": 9, "sameAs": 0}]}
                """);

        assertThat(match(model, List.of("Singular Value Decomposition", "Diagonalization"),
                List.of("Matrix trace", "SVD", "Projections")))
                .containsOnly(entry("Matrix trace", "Singular Value Decomposition"),
                        entry("Projections", "Projections"), entry("SVD", "SVD"));
        assertThat(model.questions.getFirst().text()).isEqualTo("""
                Existing topics:
                0. Diagonalization
                1. Singular Value Decomposition

                New names:
                0. Matrix trace
                1. Projections
                2. SVD""");
    }

    @Test
    void asksTheSameWhateverTheOrder() {
        var model = new FakeModel(question -> "{\"matches\": []}");

        match(model, List.of("A", "B"), List.of("Norms", "norm of a matrix", "Rank"));
        match(model, List.of("B", "A"), List.of("Rank", "Norms", "norm of a matrix"));

        assertThat(model.questions).hasSize(2);
        assertThat(model.questions.get(0)).isEqualTo(model.questions.get(1));
    }

    @Test
    void comparesWithAtMostThreeHundredAtATime() {
        var model = new FakeModel(question -> question.text().contains("0. Topic 300\n")
                ? "{\"matches\": [{\"new\": 0, \"sameAs\": 1}]}" : "{\"matches\": []}");
        List<String> existing = IntStream.range(0, 400).mapToObj("Topic %03d"::formatted).toList();

        assertThat(match(model, existing, List.of("Limits")))
                .containsOnly(entry("Limits", "Topic 301"));
        assertThat(model.questions).hasSize(2).allSatisfy(question ->
                assertThat(question.text().lines().filter(line -> line.contains("Topic ")).count()).isLessThanOrEqualTo(300));
    }

    @Test
    void asksAboutTwentyAtATime() {
        var model = new FakeModel(question -> "{\"matches\": []}");

        match(model, List.of("Limits"),
                IntStream.range(0, 45).mapToObj(number -> "Topic " + number).toList());

        assertThat(model.questions).hasSize(3);
    }

    private static Map<String, String> match(FakeModel model, List<String> existing, List<String> found) {
        return new TopicMatcher(model).match(existing, found, () -> {});
    }
}
