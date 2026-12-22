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

    /** The source is empty when the date comes from Canvas itself. */
    public record Exam(String name, LocalDate date, String source) {}

    private record Due(String name, Timestamp dueAt) {}

    public List<Exam> of(UUID courseId) {
        Stream<Exam> inCanvas = jdbc.sql("SELECT name, due_at FROM assignments WHERE course_id = :course AND due_at IS NOT NULL")
                .param("course", courseId).query(Due.class).list().stream().filter(due -> ExamDates.isExam(due.name()))
                .map(due -> new Exam(shortName(due.name()), LocalDate.ofInstant(due.dueAt().toInstant(), clock.getZone()), null));
        List<Exam> exams = new ArrayList<>(inCanvas.toList());

        List<Exam> inText = jdbc.sql("""
                SELECT e.name, e.exam_date AS date, COALESCE(n.title, a.name, 'Syllabus') AS source FROM exams e
                JOIN item_readings r ON r.id = e.reading_id
                LEFT JOIN announcements n ON r.kind = 'ANNOUNCEMENT' AND n.id = r.item_id
                LEFT JOIN assignments a ON r.kind = 'ASSIGNMENT' AND a.id = r.item_id
                WHERE r.course_id = :course ORDER BY e.exam_date, n.posted_at DESC NULLS LAST, e.name, e.id
                """).param("course", courseId).query(Exam.class).list();
        for (Exam exam : inText) {
            if (exams.stream().noneMatch(other ->
                    Math.abs(other.date().toEpochDay() - exam.date().toEpochDay()) <= SAME_EXAM_DAYS)) {
                exams.add(exam);
            }
        }
        exams.sort(Comparator.comparing(Exam::date).thenComparing(Exam::name));
        return exams;
    }

    /** Teachers add instructions after a dash, such as "Final Exam - Requires a webcam". */
    private static String shortName(String name) {
        String start = name.split(" [-–] ", 2)[0];
        return ExamDates.isExam(start) ? start : name;
    }
}
