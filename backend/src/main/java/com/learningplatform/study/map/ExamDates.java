package com.learningplatform.study.map;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/** Reads the day of an exam from a sentence. A wrong date is worse than none, so anything unclear gives none. */
final class ExamDates {
    private static final Predicate<String> EXAM = Pattern.compile("""
            (?i)\\b(exams?|midterms?|tests?\\s*\\#?\\d+
            |finals?(?!\\s+(project|paper|essay|report|presentation|reflection|draft|version|submission|grade)))\\b
            """, Pattern.COMMENTS).asPredicate();
    private static final Predicate<String> AROUND_EXAM =
            Pattern.compile("(?i)\\b(reviews?|practice|sample|upload|make-?up)\\b").asPredicate();

    /** Titles are short, so "final" alone must be the last word: a "Final Sprint Demo" isn't an exam. */
    private static final Predicate<String> EXAM_TITLE = Pattern.compile(
            "(?i)\\b(exams?|midterms?|tests?\\s*#?\\d+|finals)\\b|\\bfinal\\s*($|[(:])").asPredicate();
    private static final Predicate<String> OTHER_WORK = Pattern.compile("""
            (?i)\\b(study\\s*guides?|corrections?|prep(aration)?|projects?|demos?|surveys?|feedback|reflections?
            |papers?|essays?|reports?|presentations?|cheat\\s*sheets?)\\b
            """, Pattern.COMMENTS).asPredicate();

    private static final Pattern DATE = Pattern.compile("""
            (?i)(?:\\b(?<weekday>mon|tue|wed|thu|fri|sat|sun|fr)[a-z]*\\.?,?\\s+(?:the\\s+)?)?
            (?:(?<![\\d/.-])(?<month>\\d{1,2})/(?<day>\\d{1,2})(?:/(?<year>\\d{4}|\\d{2}))?(?![\\d/])
            |(?<![\\d-])(?<isoYear>\\d{4})-(?<isoMonth>\\d{2})-(?<isoDay>\\d{2})(?!\\d)
            |\\b(?<name>jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+
             (?<nameDay>\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(?<nameYear>\\d{4}))?(?!\\d))
            """, Pattern.COMMENTS);

    private ExamDates() {}

    /** Whether a title is that of an exam itself, and not of a review or other work around it. */
    static boolean isExam(String title) {
        return EXAM_TITLE.test(title) && !AROUND_EXAM.test(title) && !OTHER_WORK.test(title);
    }

    /** The one day within the class that the sentence gives for an exam. */
    static Optional<LocalDate> check(String sentence, LocalDate start, LocalDate end) {
        if (!EXAM.test(sentence) || AROUND_EXAM.test(sentence)) {
            return Optional.empty();
        }
        List<LocalDate> days = DATE.matcher(sentence).results()
                .flatMap(match -> days(match, start, end).stream()).distinct().toList();
        return days.size() == 1 ? Optional.of(days.getFirst()) : Optional.empty();
    }

    private static List<LocalDate> days(MatchResult match, LocalDate start, LocalDate end) {
        int month = match.group("name") != null ? month(match.group("name"))
                : Integer.parseInt(first(match, "month", "isoMonth"));
        int day = Integer.parseInt(first(match, "day", "isoDay", "nameDay"));
        String year = first(match, "year", "isoYear", "nameYear");
        IntStream years = year == null ? IntStream.rangeClosed(start.getYear(), end.getYear())
                : IntStream.of(Integer.parseInt(year) + (year.length() == 2 ? 2000 : 0));

        List<LocalDate> days = new ArrayList<>();
        years.forEach(number -> {
            try {
                LocalDate date = LocalDate.of(number, month, day);
                if (!date.isBefore(start) && !date.isAfter(end) && isOn(date, match.group("weekday"))) {
                    days.add(date);
                }
            } catch (DateTimeException e) {
                // There is no such day.
            }
        });
        return days;
    }

    /** Another weekday means that the sentence is about another year. */
    private static boolean isOn(LocalDate date, String weekday) {
        DayOfWeek day = date.getDayOfWeek();
        return weekday == null || day.name().startsWith(weekday.toUpperCase(Locale.ROOT));
    }

    private static int month(String name) {
        return IntStream.rangeClosed(1, 12).filter(number -> Month.of(number)
                .getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT)
                .startsWith(name.toLowerCase(Locale.ROOT))).findFirst().orElseThrow();
    }

    private static String first(MatchResult match, String... groups) {
        for (String group : groups) {
            if (match.group(group) != null) {
                return match.group(group);
            }
        }
        return null;
    }
}
