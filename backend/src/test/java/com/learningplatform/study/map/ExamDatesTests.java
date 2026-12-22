package com.learningplatform.study.map;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import com.learningplatform.study.StudyTest;
import com.learningplatform.study.map.Exams.Exam;

class ExamDatesTests extends StudyTest {
    private static final LocalDate START = LocalDate.of(2026, 8, 20);
    private static final LocalDate END = LocalDate.of(2026, 12, 12);

    @Autowired
    private Exams exams;

    @Autowired
    private Clock clock;

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            EXAM 2 (Fr. 11/13) covers 3.1-3.6                | 2026-11-13
            The Final Exam will open on Friday 12/4          | 2026-12-04
            Midterm 1: October 2nd, in class                 | 2026-10-02
            Test 1 is on Fri, Oct. 2, 2026                   | 2026-10-02
            The final is on 12/4/26 at 9:00                  | 2026-12-04
            Exam 1: 2026-10-02 (yes, 10/2)                   | 2026-10-02
            """)
    void findsTheDay(String sentence, String expected) {
        assertThat(ExamDates.check(sentence, START, END)).contains(LocalDate.parse(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "This is a timed quiz and the allocated time is 30 minutes",
            "11/19/26",
            "I will hold a Final Review tonight, Thursday, 12/3",
            "The final exam is on July 2",
            "The final exam is on 12/4/25",
            // That day is a Friday, so the sentence is about another year.
            "The final exam is on Thursday, 12/4",
            "Exam 1 is on 10/2 and exam 2 is on 11/13",
            "The final project is due 12/4",
            "Exam 1 is on 13/45",
            "The final exam is on 2/30"})
    void rejectsWhatIsNotTheDayOfAnExam(String sentence) {
        assertThat(ExamDates.check(sentence, START, END)).isEmpty();
    }

    @Test
    void picksTheYearInsideTheTerm() {
        assertThat(ExamDates.check("Midterm on 1/15", LocalDate.of(2026, 11, 1), LocalDate.of(2027, 2, 1)))
                .contains(LocalDate.of(2027, 1, 15));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Exam 1", "Midterm", "MAT 343 Final Exam", "Final"})
    void recognisesExamsInCanvas(String title) {
        assertThat(ExamDates.isExam(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Exam 1 Review", "Practice Midterm", "Exam 2 Upload", "Final Project", "Example 3", "Homework 1"})
    void leavesOutWorkAroundExams(String title) {
        assertThat(ExamDates.isExam(title)).isFalse();
    }

    @Test
    void prefersCanvasDatesOverDatesInText() throws Exception {
        UUID course = course(adaId, "MAT");
        LocalDate today = LocalDate.now(clock);
        assignment(course, "Exam 1", null, at(today.plusDays(10)));
        announcement(course, "News", "<p>Exam 1 is on %s.</p><p>Exam 2 is on %s.</p>"
                .formatted(today.plusDays(13), today.plusDays(20)), at(-1));
        announcement(course, "More news", "<p>Exam 2 is on %s.</p><p>Exam 3 is on %s.</p>"
                .formatted(today.plusDays(20), today.plusYears(1)), at(-2));
        model.answer(question -> "{\"exams\": [" + String.join(",", question.text().lines()
                .filter(line -> line.startsWith("Exam")).map(line -> "{\"name\": \"%s\", \"sentence\": \"%s\"}"
                        .formatted(line.substring(0, 6), line)).toList()) + "]}");

        worker.work();

        assertThat(exams.of(course)).containsExactly(new Exam("Exam 1", today.plusDays(10), null),
                new Exam("Exam 2", today.plusDays(20), "News"));
    }

    @Test
    void usesDueDatesWhenTheClassHasNoDates() throws Exception {
        UUID course = course(adaId, "MAT");
        jdbc.update("UPDATE courses SET starts_at = NULL, ends_at = NULL");
        LocalDate today = LocalDate.now(clock);
        assignment(course, "First", null, at(today));
        assignment(course, "Last", null, at(today.plusDays(20)));
        announcement(course, "A", "<p>Exam 1 is on %s.</p>".formatted(today.plusDays(33)), at(-1));
        announcement(course, "B", "<p>Exam 2 is on %s.</p>".formatted(today.plusDays(36)), at(-1));
        model.answer(question -> "{\"exams\": [{\"name\": \"Exam\", \"sentence\": \"%s\"}]}"
                .formatted(question.text().lines().toList().getLast()));

        worker.work();

        assertThat(exams.of(course)).extracting(Exam::source).containsExactly("A");
    }

    private Timestamp at(LocalDate day) {
        return Timestamp.from(day.atTime(23, 59).atZone(clock.getZone()).toInstant().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void leavesInstructionsOutOfTheName() {
        UUID course = course(adaId, "CSE");
        assignment(course, "Final Exam - Requires LockDown Browser + Webcam", null, at(9));
        assignment(course, "CSE 360 - Midterm", null, at(2));
        assertThat(exams.of(course)).extracting(Exam::name).containsExactly("CSE 360 - Midterm", "Final Exam");
    }
}
