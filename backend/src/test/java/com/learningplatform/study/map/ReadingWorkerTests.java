package com.learningplatform.study.map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpSession;

import com.learningplatform.canvas.SyncFinishedEvent;
import com.learningplatform.study.StudyTest;
import com.learningplatform.study.model.BadAnswerException;
import com.learningplatform.study.model.ModelOfflineException;

class ReadingWorkerTests extends StudyTest {
    private static final String LONG = "Words about the subject of this class, repeated until it is long enough. ".repeat(3);

    @Autowired
    private ApplicationEventPublisher events;

    @Test
    void readsTheMostUsefulThingsFirst() throws Exception {
        UUID course = course(adaId, "MAT");
        jdbc.update("UPDATE courses SET syllabus_html = '<p>Rules</p>' WHERE id = ?", course);
        assignment(course, "Old", "<p>x</p>", at(-3));
        assignment(course, "Later", "<p>x</p>", at(9));
        assignment(course, "Soon", "<p>x</p>", at(2));
        assignment(course, "Only a title", "", at(1));
        announcement(course, "First news", "<p>x</p>", at(-9));
        announcement(course, "Latest news", "<p>x</p>", at(-1));
        UUID early = file(course, "Week 1.docx", LONG);
        UUID late = page(course, "Week 2", "<p>x</p>");
        file(course, "Loose.docx", LONG);
        module(course, "Week 1", 1, early);
        module(course, "Week 2", 2, late);

        worker.work();

        assertThat(titles()).containsExactly("Soon", "Later", "Syllabus", "Latest news", "First news", "Week 2",
                "Week 1.docx", "Loose.docx", "Old");
    }

    @Test
    void savesTopicsWithTheirSourcesAndExamsOnlyFromOtherText() throws Exception {
        UUID course = course(adaId, "MAT");
        file(course, "Slides.docx", LONG);
        page(course, "Notes", "<p>Chain</p><p>rule</p>");
        assignment(course, "Homework", "<p>x</p>", at(2));
        model.answer(question -> question.text().startsWith("Slides") ? topics("Chain rule", "Limits")
                : question.text().startsWith("Notes") ? topics("Chain Rules") : topics("Homework rules"));

        worker.work();

        assertThat(strings("""
                SELECT t.name || ': ' || string_agg(r.kind || ' ' || s.pages, ', ' ORDER BY r.kind) FROM topics t
                JOIN topic_sources s ON s.topic_id = t.id JOIN item_readings r ON r.id = s.reading_id
                GROUP BY t.id ORDER BY lower(t.name)
                """)).hasSize(2).last().isEqualTo("Limits: FILE [1]");
        assertThat(strings("SELECT count(*)::text FROM topic_sources")).containsExactly("3");
        assertThat(model.questions).anySatisfy(question -> assertThat(question.text()).isEqualTo("Notes\n\n[Page 1]\nChain\nrule"));
    }

    @Test
    void neverReadsTheSameVersionTwice() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "Notes", "<p>x</p>");
        file(course, "Slides.docx", LONG);
        worker.work();
        assertThat(titles()).hasSize(2);

        worker.work();
        assertThat(titles()).hasSize(2);

        jdbc.update("UPDATE pages SET body_html = '<p>New</p>'");
        worker.work();
        assertThat(titles()).hasSize(3).last().isEqualTo("Notes");
    }

    @Test
    void aReplacedFileReplacesItsTopicsAndKeepsTips() throws Exception {
        UUID course = course(adaId, "MAT");
        UUID file = file(course, "Slides.docx", LONG);
        model.answer(question -> topics("Limits", "Derivatives"));
        worker.work();
        jdbc.update("INSERT INTO tips (id, user_id, text, created_at) VALUES (gen_random_uuid(), ?, 'Hard', now())", adaId);
        jdbc.update("INSERT INTO tip_topics SELECT tips.id, topics.id FROM tips, topics WHERE topics.name = 'Limits'");

        store(file, LONG, at(-1));
        model.answer(question -> topics("Limits", "Integrals"));
        worker.work();

        assertThat(strings("SELECT name FROM topics ORDER BY name")).containsExactly("Integrals", "Limits");
        assertThat(strings("SELECT t.name FROM tip_topics JOIN topics t ON t.id = topic_id")).containsExactly("Limits");
    }

    @Test
    void forgetsTopicsOfThingsThatAreGone() throws Exception {
        UUID course = course(adaId, "MAT");
        UUID page = page(course, "Notes", "<p>x</p>");
        model.answer(question -> topics("Limits"));
        worker.work();

        jdbc.update("DELETE FROM pages WHERE id = ?", page);
        worker.work();

        assertThat(strings("SELECT name FROM topics")).isEmpty();
        assertThat(strings("SELECT kind FROM item_readings")).isEmpty();
    }

    @Test
    void triesABadAnswerAgainAfterEachSyncButOnlyThreeTimes() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "Bad", "<p>x</p>");
        page(course, "Good", "<p>x</p>");
        model.answer(question -> {
            if (question.text().startsWith("Bad")) {
                throw new BadAnswerException("Cut off");
            }
            return topics("Limits");
        });

        worker.work();
        worker.work();
        assertThat(titles()).containsExactlyInAnyOrder("Bad", "Good");
        assertThat(strings("SELECT name FROM topics")).containsExactly("Limits");

        for (int sync = 0; sync < 5; sync++) {
            events.publishEvent(new SyncFinishedEvent(adaId));
            worker.work();
        }
        assertThat(titles()).filteredOn("Bad"::equals).hasSize(3);
    }

    @Test
    void waitsWithoutBlameWhenOllamaIsOff() throws Exception {
        page(course(adaId, "MAT"), "Notes", "<p>x</p>");
        model.answer(question -> {
            throw new ModelOfflineException("Off", null);
        });

        worker.work();

        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.offline").value(true))
                .andExpect(jsonPath("$.left").value(1));
        assertThat(strings("SELECT status FROM item_readings")).isEmpty();

        model.answer(question -> topics("Limits"));
        worker.work();
        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.offline").value(false))
                .andExpect(jsonPath("$.left").value(0));
    }

    @Test
    void pausesAfterTheCurrentPieceAndContinuesWithoutRepeating() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "A", "<p>x</p>");
        page(course, "B", "<p>" + "word ".repeat(5000) + "</p>");
        page(course, "C", "<p>x</p>");
        model.answer(question -> {
            if (question.text().startsWith("B")) {
                pause(ada, true);
            }
            return NOTHING;
        });

        worker.work();
        assertThat(titles()).containsExactly("A", "B");
        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.paused").value(true));

        model.answer(question -> NOTHING);
        pause(ada, false);
        worker.work();
        assertThat(titles()).filteredOn("A"::equals).hasSize(1);
        assertThat(titles()).contains("C");
        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.left").value(0));
    }

    @Test
    void linksAssignmentsOnceAllMaterialIsRead() throws Exception {
        UUID course = course(adaId, "MAT");
        UUID page = page(course, "Section 6.1", "<p>x</p>");
        assignment(course, "Homework 6.1", null, at(2));
        assignment(course, "Essay", "<p>" + "Compare both ways to do it. ".repeat(10) + "</p>", at(3));
        model.answer(question -> question.text().startsWith("Topics:") ? "{\"numbers\": [0]}" : topics("Limits"));

        worker.work();
        worker.work();

        String links = """
                SELECT a.name || ': ' || t.name FROM assignment_topics l JOIN assignments a ON a.id = assignment_id
                JOIN topics t ON t.id = topic_id ORDER BY 1
                """;
        assertThat(strings(links)).containsExactly("Essay: Limits", "Homework 6.1: Limits");
        assertThat(titles()).filteredOn("Topics:"::equals).hasSize(1);

        jdbc.update("UPDATE pages SET body_html = '<p>New</p>' WHERE id = ?", page);
        model.answer(question -> question.text().startsWith("Topics:") ? NOTHING : topics("Integrals"));
        worker.work();
        assertThat(strings(links)).containsExactly("Homework 6.1: Integrals");
    }

    @Test
    void pausesWhileLinkingAssignments() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "Notes", "<p>x</p>");
        for (int number = 0; number < 3; number++) {
            assignment(course, "Essay " + number, "<p>" + "Compare both ways to do it. ".repeat(10) + "</p>", at(3));
        }
        model.answer(question -> {
            if (question.text().startsWith("Topics:")) {
                pause(ada, true);
                return NOTHING;
            }
            return topics("Limits");
        });
        worker.work();
        assertThat(titles()).filteredOn("Topics:"::equals).hasSize(1);
    }

    @Test
    void pausesWhileComparingTopics() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "A", "<p>x</p>");
        page(course, "B", "<p>x</p>");
        model.answer(question -> {
            if (question.text().startsWith("Existing topics:")) {
                pause(ada, true);
                return NOTHING;
            }
            return question.text().startsWith("A") ? topics("Limits")
                    : topics(IntStream.range(0, 45).mapToObj(number -> "Topic " + number).toArray(String[]::new));
        });
        worker.work();
        assertThat(model.questions).filteredOn(question -> question.text().startsWith("Existing topics:")).hasSize(1);
        assertThat(strings("SELECT name FROM topics")).containsExactly("Limits");
        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.left").value(1));
    }

    @Test
    void aFileThatBreaksTheReaderDoesNotStopTheRest() throws Exception {
        UUID course = course(adaId, "MAT");
        page(course, "Bad", "<p>x</p>");
        page(course, "Good", "<p>x</p>");
        model.answer(question -> {
            if (question.text().startsWith("Bad")) {
                throw new NoClassDefFoundError("missing");
            }
            return topics("Limits");
        });
        worker.work();
        assertThat(strings("SELECT name FROM topics")).containsExactly("Limits");
        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.failed").value(1));
    }

    @Test
    void listsFilesWithoutText() throws Exception {
        UUID course = course(adaId, "MAT");
        file(course, "Scan.docx", "");
        file(course, "Not here yet.docx", null);

        worker.work();

        assertThat(model.questions).isEmpty();
        perform(get("/api/reading").session(ada)).andExpect(status().isOk())
                .andExpect(jsonPath("$.skipped", contains("Scan.docx")))
                .andExpect(jsonPath("$.left").value(0));
    }

    @Test
    void leavesOutClassesThatEndedOrAreSwitchedOff() throws Exception {
        UUID ended = course(adaId, "ENDED");
        UUID off = course(adaId, "OFF");
        UUID on = course(adaId, "ON");
        jdbc.update("UPDATE courses SET ends_at = ? WHERE code IN ('ENDED', 'ON')", at(-1));
        jdbc.update("INSERT INTO class_choices VALUES (?, ?, 'OFF', FALSE), (?, ?, 'ON', TRUE)", adaId, CANVAS, adaId, CANVAS);
        for (UUID course : List.of(ended, off, on)) {
            page(course, "Page of " + course, "<p>x</p>");
        }

        worker.work();

        assertThat(titles()).containsExactly("Page of " + on);
    }

    @Test
    void keepsAccountsApart() throws Exception {
        MockHttpSession bob = signUp("bob@example.com");
        page(course(adaId, "MAT"), "Ada's", "<p>x</p>");
        page(course(userId("bob@example.com"), "MAT"), "Bob's", "<p>x</p>");
        pause(bob, true);
        model.answer(question -> topics("Limits"));

        worker.work();

        assertThat(titles()).containsExactly("Ada's");
        perform(get("/api/reading").session(ada)).andExpect(jsonPath("$.left").value(0))
                .andExpect(jsonPath("$.paused").value(false));
        perform(get("/api/reading").session(bob)).andExpect(jsonPath("$.left").value(1));
    }

    private void pause(MockHttpSession session, boolean paused) {
        try {
            sendJson(put("/api/reading/paused").session(session), "{\"paused\": %s}".formatted(paused))
                    .andExpect(status().isNoContent());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the model was given to read, without questions about matching names. */
    private List<String> titles() {
        return model.questions.stream().map(question -> question.text().lines().findFirst().orElse(""))
                .filter(title -> !title.equals("Existing topics:")).toList();
    }
}
