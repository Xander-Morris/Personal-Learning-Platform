package com.learningplatform.study.map;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/** The exams of a class: those in Canvas, and those that only a text gives a day for. */
@Repository
@RequiredArgsConstructor
public class Exams {
    /** Texts often give the day an exam opens, and Canvas the day it closes. */
    private static final int SAME_EXAM_DAYS = 3;

    private final JdbcClient jdbc;
    private final Clock clock;

    /** An exam comes from an assignment in Canvas or from a text, and then the source is the title of that text. */
    public record Exam(String name, LocalDate date, String source, UUID assignmentId) {}

    private record Mention(String name, String sentence, String source) {}

    private record Term(Timestamp startsAt, Timestamp endsAt) {}

    private record Due(UUID id, String name, Timestamp dueAt) {}

    public List<Exam> of(UUID courseId) {
        Stream<Exam> inCanvas = jdbc.sql("SELECT id, name, due_at FROM assignments WHERE course_id = :course AND due_at IS NOT NULL")
                .param("course", courseId).query(Due.class).list().stream().filter(due -> ExamDates.isExam(due.name()))
                .map(due -> new Exam(shortName(due.name()), LocalDate.ofInstant(due.dueAt().toInstant(), clock.getZone()), null,
                        due.id()));
        List<Exam> exams = new ArrayList<>(inCanvas.toList());

        List<Exam> inText = inText(courseId);
        for (Exam exam : inText) {
            if (exams.stream().noneMatch(other ->
                    Math.abs(other.date().toEpochDay() - exam.date().toEpochDay()) <= SAME_EXAM_DAYS)) {
                exams.add(exam);
            }
        }
        exams.sort(Comparator.comparing(Exam::date).thenComparing(Exam::name));
        return exams;
    }

    /** Judged each time, because Canvas may tell only later when the class runs. */
    private List<Exam> inText(UUID courseId) {
        Term term = term(courseId);
        if (term.startsAt() == null || term.endsAt() == null) {
            return List.of();
        }
        LocalDate start = LocalDate.ofInstant(term.startsAt().toInstant(), clock.getZone());
        LocalDate end = LocalDate.ofInstant(term.endsAt().toInstant(), clock.getZone());
        return jdbc.sql("""
                SELECT e.name, e.sentence, COALESCE(n.title, a.name, 'Syllabus') AS source FROM exams e
                JOIN item_readings r ON r.id = e.reading_id
                LEFT JOIN announcements n ON r.kind = 'ANNOUNCEMENT' AND n.id = r.item_id
                LEFT JOIN assignments a ON r.kind = 'ASSIGNMENT' AND a.id = r.item_id
                WHERE r.course_id = :course ORDER BY n.posted_at DESC NULLS LAST, e.name, e.id
                """).param("course", courseId).query(Mention.class).list().stream()
                .filter(mention -> ExamDates.isExam(mention.name()))
                .flatMap(mention -> ExamDates.check(mention.sentence(), start, end)
                        .map(date -> new Exam(mention.name(), date, mention.source(), null)).stream())
                .sorted(Comparator.comparing(Exam::date)).toList();
    }

    /** The first and last moment of a class. Without dates of its own, two weeks around its first and last deadline. */
    private Term term(UUID courseId) {
        return jdbc.sql("""
                SELECT COALESCE(c.starts_at, min(a.due_at) - INTERVAL '14 days') AS starts_at,
                  COALESCE(c.ends_at, max(a.due_at) + INTERVAL '14 days') AS ends_at
                FROM courses c LEFT JOIN assignments a ON a.course_id = c.id WHERE c.id = :course GROUP BY c.id
                """).param("course", courseId).query(Term.class).optional().orElse(new Term(null, null));
    }

    /** Teachers add instructions after a dash, such as "Final Exam - Requires a webcam". */
    private static String shortName(String name) {
        String start = name.split(" [-–] ", 2)[0];
        return ExamDates.isExam(start) ? start : name;
    }
}
