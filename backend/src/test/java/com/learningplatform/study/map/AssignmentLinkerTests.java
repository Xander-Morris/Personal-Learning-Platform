package com.learningplatform.study.map;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.learningplatform.study.map.AssignmentLinker.Teaching;
import com.learningplatform.study.map.AssignmentLinker.Topic;
import com.learningplatform.study.map.AssignmentLinker.Work;
import com.learningplatform.study.model.FakeModel;

class AssignmentLinkerTests {
    private static final UUID MODULE = UUID.randomUUID();
    private static final Topic A = topic("A");
    private static final Topic B = topic("B");
    private static final Topic C = topic("C");
    private static final Topic D = topic("D");
    private static final Topic E = topic("E");
    private static final String LONG = "<p>" + "Work with matrices. ".repeat(11) + "</p>";

    private final FakeModel model = new FakeModel(question -> "{\"numbers\": [1, 1, 9, -1]}");
    private final AssignmentLinker linker = new AssignmentLinker(model);

    @ParameterizedTest
    @ValueSource(strings = {"Video 6.1 Part II", "Homework_6.1", "6.1: Eigenvalues", "Section 6.1."})
    void usesMaterialWithTheSameSectionNumber(String title) {
        assertThat(linker.link(new Work(title, null, Set.of(MODULE)), List.of(
                material("Section_6.1.pdf", A), material("Section_6.10.pdf", B), material("Notes 16.1", C),
                material("6.1.2 Extra", D), inModule("Overview", E)))).containsExactly(A.id());
    }

    @Test
    void prefersLinkedMaterial() {
        String html = """
                <a href="https://canvas.example.edu/courses/1/files/22?wrap=1">Slides</a>
                <a href="https://canvas.example.edu/courses/1/pages/week-2">Week 2</a>
                """;
        assertThat(linker.link(new Work("Homework 6.1", html, Set.of(MODULE)), List.of(
                new Teaching("https://canvas.example.edu/courses/1/files/22", "x", Set.of(), List.of(A)),
                new Teaching("https://canvas.example.edu/courses/1/files/2", "y", Set.of(), List.of(B)),
                new Teaching("https://canvas.example.edu/courses/1/pages/week-2", "z", Set.of(), List.of(C)),
                material("Section 6.1", D)))).containsExactlyInAnyOrder(A.id(), C.id());
    }

    @Test
    void usesTheModuleWhenNothingElseApplies() {
        assertThat(linker.link(new Work("Homework", LONG, Set.of(MODULE)),
                List.of(material("Other", A), inModule("Slides", B)))).containsExactly(B.id());
        assertThat(model.questions).isEmpty();
    }

    @Test
    void asksTheModelOnlyAboutRealDescriptions() {
        List<Teaching> materials = List.of(material("Other", B, A));

        assertThat(linker.link(new Work("Homework", "<p>Short.</p>", Set.of()), materials)).isEmpty();
        assertThat(model.questions).isEmpty();

        assertThat(linker.link(new Work("Homework", LONG, Set.of()), materials)).containsExactly(B.id());
        assertThat(model.questions).singleElement().satisfies(question ->
                assertThat(question.text()).startsWith("Topics:\n0. A\n1. B\n\nAssignment: Homework\nWork with"));
    }

    @Test
    void asksTheModelFirstWhenTheDescriptionIsLong() {
        String html = "<a href=\"https://canvas.example.edu/courses/1/files/22\">What to build</a>"
                + "<p>" + "Test the app you built. ".repeat(90) + "</p>";
        List<Teaching> materials = List.of(
                new Teaching("https://canvas.example.edu/courses/1/files/22", "x", Set.of(), List.of(A)), material("Other", B));

        assertThat(linker.link(new Work("Homework", html, Set.of()), materials)).containsExactly(B.id());

        model.answer(question -> "{\"numbers\": []}");
        assertThat(linker.link(new Work("Homework", html, Set.of()), materials)).containsExactly(A.id());
    }

    @Test
    void offersTheModelTheThreeHundredTopicsThatAreTaughtMost() {
        Topic often = topic("Z often");
        Topic[] rare = IntStream.range(0, 400).mapToObj(number -> topic("Rare %03d".formatted(number))).toArray(Topic[]::new);

        linker.link(new Work("Homework", LONG, Set.of()),
                List.of(material("Book", rare), material("One", often), material("Two", often)));

        assertThat(model.questions).singleElement().satisfies(question -> assertThat(question.text())
                .contains("298. Rare 298\n299. Z often\n\nAssignment").doesNotContain("Rare 299"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Peer Review 6.1", "Mid-semester Survey", "Course Evaluation", "Syllabus Quiz", "Honors Contract"})
    void leavesOutWorkThatIsNotAboutTheSubject(String title) {
        assertThat(linker.link(new Work(title, LONG, Set.of(MODULE)),
                List.of(inModule("Slides 6.1", A)))).isEmpty();
        assertThat(model.questions).isEmpty();
    }

    @Test
    void keepsTheFourTopicsThatFitBest() {
        Topic common = topic("Aa common");
        assertThat(linker.link(new Work("Homework", null, Set.of(MODULE)), List.of(
                inModule("One", common, E, D, C), inModule("Two", E, B, A), material("Three", common))))
                .containsExactly(E.id(), A.id(), B.id(), C.id());
    }

    private static Topic topic(String name) {
        return new Topic(UUID.randomUUID(), name);
    }

    private static Teaching material(String title, Topic... topics) {
        return new Teaching("https://canvas.example.edu/" + title.hashCode(), title, Set.of(), Stream.of(topics).toList());
    }

    private static Teaching inModule(String title, Topic... topics) {
        return new Teaching("https://canvas.example.edu/" + title.hashCode(), title, Set.of(MODULE), Stream.of(topics).toList());
    }
}
