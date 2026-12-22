package com.learningplatform.study.today;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.learningplatform.study.map.Exams.Exam;
import com.learningplatform.study.today.Snapshot.Source;
import com.learningplatform.study.today.Snapshot.Topic;
import com.learningplatform.study.today.Snapshot.Work;
import com.learningplatform.study.today.Today.TopicItem;
import com.learningplatform.study.today.Today.WorkItem;

class RankingTests {
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 5);
    private static final UUID COURSE = UUID.randomUUID();

    private final List<Work> work = new ArrayList<>();
    private final List<Topic> topics = new ArrayList<>();
    private final List<Exam> exams = new ArrayList<>();
    private final Set<UUID> dismissedWork = new HashSet<>();
    private final Map<UUID, Set<String>> dismissedTopics = new HashMap<>();

    // Do next

    @Test
    void listsWorkDueWithinSevenDays() {
        work("Today", 0);
        work("In 7 days", 7);
        work("In 8 days", 8);
        work("Yesterday", -1);
        assertThat(doNext()).containsExactly("Today", "In 7 days");
    }

    @Test
    void listsMissingWorkOfTheLastTwoWeeks() {
        add(due("14 days ago", -14).missing());
        add(due("15 days ago", -15).missing());
        add(due("Zero for now", -2).missing().scored(0, 10));
        assertThat(rank().doNext()).extracting(WorkItem::name, WorkItem::missing).containsExactly(
                tuple("14 days ago", true),
                tuple("Zero for now", true));
    }

    @Test
    void leavesOutFinishedWork() {
        add(due("Submitted", 1).submitted());
        add(due("Excused", 1).excused());
        add(due("Graded on paper", 1).scored(9, 10));
        add(due("Late but handed in", -1).missing().submitted());
        dismissedWork.add(work("Dismissed", 1));
        assertThat(doNext()).isEmpty();
    }

    @Test
    void ordersByDueDateThenPointsAndStopsAtFive() {
        add(due("Small", 2).scored(null, 5));
        add(due("Big", 2).scored(null, 50));
        add(due("Unknown", 2).scored(null, null));
        work("First", 1);
        work("Fourth", 3);
        work("Fifth", 4);
        assertThat(doNext()).containsExactly("First", "Big", "Small", "Unknown", "Fourth");
    }

    @Test
    void missingWorkDoesNotPushOutUpcomingWork() {
        for (int day = 1; day <= 5; day++) {
            add(due("Missing " + day, -day).missing());
        }
        work("Tomorrow", 1);
        assertThat(doNext()).containsExactly("Missing 4", "Missing 3", "Missing 2", "Missing 1", "Tomorrow");
    }

    @Test
    void startsWithTheMaterialThatCoversMost() {
        UUID a = topic("Limits", -3, new Source("Notes", List.of(1), "n"), new Source("Slides", List.of(9, 3), "s"));
        UUID b = topic("Chain rule", -3, new Source("Slides", List.of(3, 4), "s"));
        work("Homework", 1, a, b);
        WorkItem item = rank().doNext().getFirst();
        assertThat(item.topics()).extracting(Today.TopicName::name).containsExactly("Chain rule", "Limits");
        assertThat(item.startWith()).isEqualTo(new Source("Slides", List.of(3, 4, 9), "s"));
    }

    @Test
    void worksWithoutTopics() {
        work("Homework", 1);
        assertThat(rank().doNext().getFirst().startWith()).isNull();
    }

    // Learn

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            -3  | 2  | New this week, and Lab 6 uses it.
            -7  | 15 | New this week.
            -14 | 15 | New in the last two weeks.
            -8  | 14 | New in the last two weeks, and Lab 6 uses it.
            -20 | 14 | Lab 6 uses this.
            3   | 5  | Lab 6 uses this.
            -15 | 15 |
            """)
    void saysWhyToLearn(int taught, int due, String reason) {
        work("Lab 6", due, topic("Recursion", taught));
        assertThat(rank().learn()).extracting(TopicItem::reason)
                .isEqualTo(reason == null ? List.of() : List.of(reason));
        assertThat(rank().review()).isEmpty();
    }

    @Test
    void learnsTopicsThatCanvasGivesNoDateFor() {
        work("Lab 6", 2, topic("Recursion", null));
        assertThat(learn()).containsExactly("Recursion");
    }

    @Test
    void learnsWhatIsNeededFirst() {
        topic("Only new", -1);
        UUID later = topic("Later", -1);
        UUID sooner = topic("Sooner", -10);
        work("B", 6, later);
        work("A", 3, sooner);
        for (int i = 0; i < 4; i++) {
            topic("New " + i, -5);
        }
        assertThat(learn()).containsExactly("Sooner", "Later", "Only new", "New 0", "New 1");
    }

    @Test
    void doesNotCountFinishedWork() {
        add(due("Lab 6", 2).submitted().uses(topic("Recursion", null)));
        assertThat(learn()).isEmpty();
    }

    // Review

    @Test
    void reviewsTopicsWithATip() {
        tipped("Limits", -40);
        assertThat(rank().review()).extracting(TopicItem::reason).containsExactly("You added a tip about this.");
    }

    @Test
    void reviewsAfterALowScore() {
        add(due("Quiz 2", -30).scored(6, 10).uses(topic("Limits", -40)));
        add(due("Quiz 3", -30).scored(74, 100).uses(topic("Below", -40)));
        add(due("Quiz 4", -30).scored(75, 100).uses(topic("Enough", -40)));
        add(due("Quiz 5", -30).scored(0, 0).uses(topic("No points", -40)));
        add(due("Quiz 6", -30).scored(1, 10).excused().uses(topic("Excused", -40)));
        assertThat(rank().review()).extracting(TopicItem::name, TopicItem::reason).containsExactly(
                tuple("Below", "You scored 74/100 on Quiz 3."),
                tuple("Limits", "You scored 6/10 on Quiz 2."));
    }

    @Test
    void namesTheLowestScore() {
        UUID topic = topic("Limits", -40);
        add(due("Quiz 1", -30).scored(7, 10).uses(topic));
        add(due("Quiz 2", -20).scored(5.5, 10).uses(topic));
        assertThat(rank().review()).extracting(TopicItem::reason).containsExactly("You scored 5.5/10 on Quiz 2.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            9  |      | Midterm is in 9 days.
            14 |      | Midterm is in 14 days.
            1  |      | Midterm is tomorrow.
            0  |      | Midterm is today.
            9  | News | Midterm is in 9 days, according to “News”.
            15 |      |
            -1 |      |
            """)
    void reviewsBeforeAnExam(int days, String source, String reason) {
        topic("Limits", -40);
        exams.add(new Exam("Midterm", TODAY.plusDays(days), source, null));
        assertThat(rank().review()).extracting(TopicItem::reason)
                .isEqualTo(reason == null ? List.of() : List.of(reason));
    }

    @Test
    void examsCoverWhatCameAfterThePreviousOne() {
        exams.add(new Exam("Exam 1", TODAY.minusDays(30), null, null));
        exams.add(new Exam("Exam 2", TODAY.plusDays(5), null, null));
        topic("Before", -31);
        topic("On the day", -30);
        topic("After", -29);
        topic("No date", null);
        assertThat(review()).containsExactly("After");
    }

    @Test
    void aFinalCoversEverything() {
        exams.add(new Exam("Exam 1", TODAY.minusDays(30), null, null));
        exams.add(new Exam("Final Exam", TODAY.plusDays(5), null, null));
        topic("Before", -31);
        topic("No date", null);
        assertThat(review()).containsExactly("Before", "No date");
    }

    @Test
    void examsOnlyCountInTheirOwnClass() {
        topics.add(new Topic(UUID.randomUUID(), UUID.randomUUID(), "CSE", "Loops", TODAY.minusDays(40), List.of(), List.of()));
        exams.add(new Exam("Final", TODAY.plusDays(5), null, null));
        assertThat(review()).isEmpty();
    }

    @Test
    void reviewsOldTopicsThatComeBack() {
        work("Homework 4", 14, topic("Old", -22), topic("Older", -35), topic("Not old", -21));
        assertThat(rank().review()).extracting(TopicItem::name, TopicItem::reason).containsExactly(
                tuple("Old", "Homework 4 uses this, and it was taught 3 weeks ago."),
                tuple("Older", "Homework 4 uses this, and it was taught 5 weeks ago."));
        assertThat(learn()).containsExactly("Not old");
    }

    @Test
    void ordersByReasonsAndStopsAtFive() {
        exams.add(new Exam("Midterm", TODAY.plusDays(9), null, null));
        UUID scored = topic("Scored", -40);
        add(due("Quiz 2", -30).scored(6, 10).uses(scored));
        tipped("Tipped", -40);
        for (int i = 0; i < 5; i++) {
            topic("Exam only " + i, -40);
        }
        assertThat(rank().review()).extracting(TopicItem::name)
                .containsExactly("Tipped", "Scored", "Exam only 0", "Exam only 1", "Exam only 2");
        assertThat(rank().review().get(1).reason()).isEqualTo("You scored 6/10 on Quiz 2. Midterm is in 9 days.");
    }

    @Test
    void reviewsWhatTheClassUsesMostWhenReasonsAreEqual() {
        exams.add(new Exam("Final Exam", TODAY.plusDays(5), null, null));
        topic("A rare one", -40, source("a"));
        topic("Taught twice", -40, source("a"), source("b"));
        UUID used = topic("Used twice", -40, source("a"));
        work("Homework 1", -30, used);
        work("Homework 2", -29, used);
        assertThat(review()).containsExactly("Used twice", "Taught twice", "A rare one");
    }

    @Test
    void reviewsForTheNearestExamFirst() {
        UUID other = UUID.randomUUID();
        topics.add(new Topic(UUID.randomUUID(), other, "CSE", "Loops", TODAY.minusDays(40),
                List.of(source("a"), source("b")), List.of()));
        topic("Matrices", -40, source("a"));
        exams.add(new Exam("Final Exam", TODAY.plusDays(5), null, null));
        var snapshot = new Snapshot(work, topics, Map.of(COURSE, exams,
                other, List.of(new Exam("Final Exam", TODAY.plusDays(12), null, null))), Set.of(), Map.of());
        assertThat(names(Ranking.rank(snapshot, TODAY).review().stream())).containsExactly("Matrices", "Loops");
    }

    @Test
    void learnsWhatTheClassUsesMostWhenEquallyNew() {
        topic("A rare one", -3, source("a"));
        topic("Taught twice", -3, source("a"), source("b"));
        assertThat(learn()).containsExactly("Taught twice", "A rare one");
    }

    @Test
    void showsATopicInOnePartOnly() {
        UUID isNew = topic("New", -3);
        UUID known = topic("Known for a while", -22);
        work("Lab 6", 2, isNew, known);
        assertThat(learn()).containsExactly("New");
        assertThat(review()).containsExactly("Known for a while");
    }

    @Test
    void aTipOrALowScoreMovesANewTopicToReview() {
        tipped("Tipped", -3);
        add(due("Quiz 2", -1).scored(2, 10).uses(topic("Scored", -3)));
        assertThat(learn()).isEmpty();
        assertThat(review()).containsExactly("Tipped", "Scored");
    }

    @Test
    void aFinishedExamIsNoReasonToReviewButStillABoundary() {
        UUID handedIn = add(due("Exam 1", 3).submitted());
        UUID dismissed = work("Exam 2", 5);
        dismissedWork.add(dismissed);
        topic("Limits", -40);
        exams.add(new Exam("Exam 1", TODAY.plusDays(3), null, handedIn));
        exams.add(new Exam("Exam 2", TODAY.plusDays(5), null, dismissed));
        exams.add(new Exam("Exam 3", TODAY.plusDays(9), null, null));
        assertThat(review()).isEmpty();

        exams.add(new Exam("Final Exam", TODAY.plusDays(12), null, null));
        assertThat(rank().review()).extracting(TopicItem::reason).containsExactly("Final Exam is in 12 days.");
    }

    // Dismissals

    @Test
    void aDismissedTopicStaysHiddenUntilThereIsANewReason() {
        UUID topic = topic("Limits", -40);
        UUID quiz = add(due("Quiz 2", -30).scored(6, 10).uses(topic));
        assertThat(Ranking.reasonKeys(snapshot(), TODAY, topic)).containsExactly("score:" + quiz);
        dismissedTopics.put(topic, Set.of("score:" + quiz));
        assertThat(review()).isEmpty();

        exams.add(new Exam("Midterm", TODAY.plusDays(9), null, null));
        assertThat(review()).containsExactly("Limits");
    }

    @Test
    void aDismissedNewTopicStaysHiddenUntilOtherWorkUsesIt() {
        UUID topic = topic("Recursion", -3);
        work("Lab 6", 2, topic);
        dismissedTopics.put(topic, Ranking.reasonKeys(snapshot(), TODAY, topic));
        assertThat(learn()).isEmpty();

        work("Lab 7", 5, topic);
        assertThat(learn()).containsExactly("Recursion");
    }

    // Building the snapshot

    private UUID topic(String name, Integer taught, Source... sources) {
        return topic(name, taught, List.of(), sources);
    }

    private static Source source(String url) {
        return new Source(url, List.of(1), url);
    }

    private void tipped(String name, int taught) {
        topic(name, taught, List.of(UUID.randomUUID()));
    }

    private UUID topic(String name, Integer taught, List<UUID> tips, Source... sources) {
        UUID id = UUID.randomUUID();
        topics.add(new Topic(id, COURSE, "MAT 265", name, taught == null ? null : TODAY.plusDays(taught),
                List.of(sources), tips));
        return id;
    }

    private UUID work(String name, int due, UUID... uses) {
        return add(due(name, due).uses(uses));
    }

    private UUID add(WorkBuilder builder) {
        work.add(builder.build());
        return builder.id;
    }

    private static WorkBuilder due(String name, int days) {
        return new WorkBuilder(name, days);
    }

    private static class WorkBuilder {
        private final UUID id = UUID.randomUUID();
        private final String name;
        private final LocalDate due;
        private Double points = 10.0;
        private Double score;
        private boolean submitted;
        private boolean missing;
        private boolean excused;
        private List<UUID> topics = List.of();

        WorkBuilder(String name, int days) {
            this.name = name;
            this.due = TODAY.plusDays(days);
        }

        WorkBuilder scored(Number score, Number points) {
            this.score = score == null ? null : score.doubleValue();
            this.points = points == null ? null : points.doubleValue();
            return this;
        }

        WorkBuilder submitted() {
            submitted = true;
            return this;
        }

        WorkBuilder missing() {
            missing = true;
            return this;
        }

        WorkBuilder excused() {
            excused = true;
            return this;
        }

        WorkBuilder uses(UUID... topics) {
            this.topics = List.of(topics);
            return this;
        }

        Work build() {
            return new Work(id, COURSE, "MAT 265", name, due.atTime(23, 59).toInstant(ZoneOffset.UTC), due, points, score,
                    submitted, missing, excused, "https://canvas.example.edu/a", topics);
        }
    }

    private Snapshot snapshot() {
        return new Snapshot(work, topics, Map.of(COURSE, exams), dismissedWork, dismissedTopics);
    }

    private Today rank() {
        return Ranking.rank(snapshot(), TODAY);
    }

    private List<String> doNext() {
        return rank().doNext().stream().map(WorkItem::name).toList();
    }

    private List<String> learn() {
        return names(rank().learn().stream());
    }

    private List<String> review() {
        return names(rank().review().stream());
    }

    private static List<String> names(Stream<TopicItem> items) {
        return items.map(TopicItem::name).toList();
    }
}
