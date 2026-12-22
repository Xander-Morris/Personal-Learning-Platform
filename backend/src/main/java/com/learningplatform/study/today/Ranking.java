package com.learningplatform.study.today;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.learningplatform.study.map.Exams.Exam;
import com.learningplatform.study.today.Snapshot.Source;
import com.learningplatform.study.today.Snapshot.Topic;
import com.learningplatform.study.today.Snapshot.Work;
import com.learningplatform.study.today.Today.TopicItem;
import com.learningplatform.study.today.Today.TopicName;
import com.learningplatform.study.today.Today.WorkItem;

/** The rules that decide what to do next, learn and review. The same facts always give the same page. */
final class Ranking {
    private static final int MAX_ITEMS = 5;
    private static final int DUE_DAYS = 7;
    private static final int MISSING_DAYS = 14;
    private static final int SOON_DAYS = 14;
    private static final int NEW_DAYS = 14;
    private static final int OLD_DAYS = 21;
    private static final double LOW_SCORE = 0.75;

    /** A tip or a low score. These bring even a new topic to Review. */
    private static final int HARD = 3;

    /** The key tells one reason from another, so a dismissed topic comes back only for a new one. */
    private record Reason(String key, int strength, String text) {}

    private final Snapshot snapshot;
    private final LocalDate today;
    private final Map<UUID, List<Work>> workByTopic = new HashMap<>();
    private final Set<UUID> finished = new HashSet<>();

    private Ranking(Snapshot snapshot, LocalDate today) {
        this.snapshot = snapshot;
        this.today = today;
        snapshot.work().stream().filter(work -> !isOpen(work)).map(Work::id).forEach(finished::add);
        snapshot.work().forEach(work -> work.topicIds()
                .forEach(topic -> workByTopic.computeIfAbsent(topic, id -> new ArrayList<>()).add(work)));
    }

    static Today rank(Snapshot snapshot, LocalDate today) {
        return new Ranking(snapshot, today).rank();
    }

    /** Everything that speaks for showing a topic now. */
    static Set<String> reasonKeys(Snapshot snapshot, LocalDate today, UUID topicId) {
        var ranking = new Ranking(snapshot, today);
        return snapshot.topics().stream().filter(topic -> topic.id().equals(topicId)).findFirst()
                .map(ranking::keys).orElse(Set.of());
    }

    private Today rank() {
        List<Topic> learn = new ArrayList<>();
        Map<Topic, List<Reason>> review = new HashMap<>();
        for (Topic topic : snapshot.topics()) {
            Set<String> dismissed = snapshot.dismissedTopics().get(topic.id());
            if (dismissed != null && dismissed.containsAll(keys(topic))) {
                continue;
            }
            List<Reason> reasons = reviewReasons(topic);
            boolean isNew = topic.taughtOn() != null && daysSince(topic) <= NEW_DAYS;
            boolean isHard = reasons.stream().anyMatch(reason -> reason.strength() >= HARD);
            if (isLearnable(topic) && !isHard && (isNew || reasons.isEmpty())) {
                learn.add(topic);
            } else if (!reasons.isEmpty()) {
                review.put(topic, reasons);
            }
        }
        return new Today(doNext(), learnItems(learn), reviewItems(review));
    }

    // Do next

    private List<WorkItem> doNext() {
        Map<UUID, Topic> topics = snapshot.topics().stream().collect(Collectors.toMap(Topic::id, topic -> topic));
        Comparator<Work> order = Comparator.comparing(Work::dueAt)
                .thenComparing(Work::points, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Work::name);
        List<Work> upcoming = snapshot.work().stream().filter(this::isOpen)
                .filter(work -> isBetween(work.dueOn(), 0, DUE_DAYS)).sorted(order).limit(MAX_ITEMS).toList();
        // Old missing work gets the places that are left, or it could hide what is due tomorrow.
        Stream<Work> missing = snapshot.work().stream().filter(this::isOpen)
                .filter(work -> work.missing() && isBetween(work.dueOn(), -MISSING_DAYS, -1))
                .sorted(Comparator.comparing(Work::dueAt).reversed().thenComparing(order))
                .limit(MAX_ITEMS - upcoming.size());
        return Stream.concat(missing, upcoming.stream()).sorted(order)
                .map(work -> workItem(work, work.topicIds().stream().map(topics::get)
                        .sorted(Comparator.comparing(Topic::name)).toList()))
                .toList();
    }

    private static WorkItem workItem(Work work, List<Topic> topics) {
        return new WorkItem(work.id(), work.name(), work.courseCode(), work.dueAt(), work.url(), work.missing(),
                topics.stream().map(topic -> new TopicName(topic.id(), topic.name())).toList(), startWith(topics));
    }

    /** The file or page that covers the most of these topics. */
    private static Source startWith(List<Topic> topics) {
        Map<String, List<Source>> byUrl = topics.stream().flatMap(topic -> topic.sources().stream())
                .collect(Collectors.groupingBy(Source::url));
        return byUrl.values().stream()
                .min(Comparator.<List<Source>>comparingInt(List::size).reversed()
                        .thenComparing(sources -> sources.getFirst().title())
                        .thenComparing(sources -> sources.getFirst().url()))
                .map(sources -> new Source(sources.getFirst().title(), sources.stream().map(Source::pages)
                        .flatMap(Collection::stream).distinct().sorted().toList(), sources.getFirst().url()))
                .orElse(null);
    }

    /** Still to be done. A score without a hand-in means it was done on paper, unless Canvas calls it missing. */
    private boolean isOpen(Work work) {
        return work.dueOn() != null && !work.submitted() && !work.excused()
                && (work.score() == null || work.missing()) && !snapshot.dismissedWork().contains(work.id());
    }

    // Learn

    private boolean isLearnable(Topic topic) {
        return nextWork(topic).isPresent() || isNew(topic);
    }

    private List<TopicItem> learnItems(List<Topic> topics) {
        return topics.stream()
                .sorted(Comparator.<Topic, LocalDate>comparing(topic -> nextWork(topic).map(Work::dueOn).orElse(null),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Topic::taughtOn, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(this::weight, Comparator.reverseOrder())
                        .thenComparing(Topic::name))
                .limit(MAX_ITEMS).map(topic -> item(topic, learnReason(topic))).toList();
    }

    private String learnReason(Topic topic) {
        Optional<String> work = nextWork(topic).map(Work::name);
        if (!isNew(topic)) {
            return work.orElseThrow() + " uses this.";
        }
        return (daysSince(topic) <= 7 ? "New this week" : "New in the last two weeks")
                + work.map(name -> ", and " + name + " uses it.").orElse(".");
    }

    // Review

    /** The most reasons first. A comprehensive exam gives every topic the same one, so then the most used topics. */
    private List<TopicItem> reviewItems(Map<Topic, List<Reason>> topics) {
        return topics.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Topic, List<Reason>>>comparingInt(
                                entry -> entry.getValue().stream().mapToInt(Reason::strength).sum()).reversed()
                        .thenComparing(entry -> nextExam(entry.getKey()).map(Exam::date).orElse(null),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(entry -> weight(entry.getKey()), Comparator.reverseOrder())
                        .thenComparing(entry -> entry.getKey().name()))
                .limit(MAX_ITEMS)
                .map(entry -> item(entry.getKey(), entry.getValue().stream().map(Reason::text).distinct()
                        .collect(Collectors.joining(" "))))
                .toList();
    }

    /** At most one of each kind, strongest first. */
    private List<Reason> reviewReasons(Topic topic) {
        return Stream.of(tip(topic), lowScore(topic), exam(topic), comesBack(topic)).flatMap(Optional::stream).toList();
    }

    private static Optional<Reason> tip(Topic topic) {
        return topic.activeTips().stream().findFirst()
                .map(tip -> new Reason("tip:" + tip, 4, "You added a tip about this."));
    }

    private Optional<Reason> lowScore(Topic topic) {
        return lowScores(topic).min(Comparator.comparingDouble(Ranking::share).thenComparing(Work::name))
                .map(work -> new Reason("score:" + work.id(), 3, "You scored %s/%s on %s."
                        .formatted(number(work.score()), number(work.points()), work.name())));
    }

    private Stream<Work> lowScores(Topic topic) {
        return uses(topic).filter(work -> !work.excused() && work.score() != null && work.points() != null
                && work.points() > 0 && share(work) < LOW_SCORE);
    }

    private static double share(Work work) {
        return work.score() / work.points();
    }

    private Optional<Reason> exam(Topic topic) {
        return nextExam(topic).map(exam -> new Reason("exam:" + exam.date(), 2, exam.name() + " is " + when(exam.date())
                + (exam.source() == null ? "." : ", according to “" + exam.source() + "”.")));
    }

    private Optional<Exam> nextExam(Topic topic) {
        List<Exam> exams = snapshot.exams().getOrDefault(topic.courseId(), List.of());
        return exams.stream().filter(exam -> !finished.contains(exam.assignmentId())).filter(exam -> isBetween(exam.date(), 0, SOON_DAYS) && covers(exam, exams, topic))
                .min(Comparator.comparing(Exam::date));
    }

    /** A final covers everything. Any other exam covers what was taught since the one before it. */
    private static boolean covers(Exam exam, List<Exam> exams, Topic topic) {
        if (exam.name().toLowerCase().contains("final")) {
            return true;
        }
        LocalDate taught = topic.taughtOn();
        return taught != null && !taught.isAfter(exam.date()) && exams.stream().map(Exam::date)
                .noneMatch(earlier -> earlier.isBefore(exam.date()) && !earlier.isBefore(taught));
    }

    private Optional<Reason> comesBack(Topic topic) {
        if (topic.taughtOn() == null || daysSince(topic) <= OLD_DAYS) {
            return Optional.empty();
        }
        return nextWork(topic).map(work -> new Reason("work:" + work.id(), 1,
                "%s uses this, and it was taught %d weeks ago.".formatted(work.name(), daysSince(topic) / 7)));
    }

    // Shared

    private Set<String> keys(Topic topic) {
        Set<String> keys = new TreeSet<>();
        reviewReasons(topic).forEach(reason -> keys.add(reason.key()));
        topic.activeTips().forEach(tip -> keys.add("tip:" + tip));
        lowScores(topic).forEach(work -> keys.add("score:" + work.id()));
        upcoming(topic).forEach(work -> keys.add("work:" + work.id()));
        if (isNew(topic)) {
            keys.add("new");
        }
        return keys;
    }

    /** How much of the class a topic is in: the places that teach it and the work that uses it. */
    private int weight(Topic topic) {
        return topic.sources().size() + workByTopic.getOrDefault(topic.id(), List.of()).size();
    }

    private Stream<Work> uses(Topic topic) {
        return workByTopic.getOrDefault(topic.id(), List.of()).stream();
    }

    private Stream<Work> upcoming(Topic topic) {
        return uses(topic).filter(work -> isOpen(work) && isBetween(work.dueOn(), 0, SOON_DAYS));
    }

    private Optional<Work> nextWork(Topic topic) {
        return upcoming(topic).min(Comparator.comparing(Work::dueAt).thenComparing(Work::name));
    }

    private boolean isNew(Topic topic) {
        return isBetween(topic.taughtOn(), -NEW_DAYS, 0);
    }

    private long daysSince(Topic topic) {
        return ChronoUnit.DAYS.between(topic.taughtOn(), today);
    }

    private boolean isBetween(LocalDate day, int first, int last) {
        return day != null && !day.isBefore(today.plusDays(first)) && !day.isAfter(today.plusDays(last));
    }

    private String when(LocalDate day) {
        long days = ChronoUnit.DAYS.between(today, day);
        return days == 0 ? "today" : days == 1 ? "tomorrow" : "in " + days + " days";
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static TopicItem item(Topic topic, String reason) {
        return new TopicItem(topic.id(), topic.name(), topic.courseCode(), reason);
    }
}
