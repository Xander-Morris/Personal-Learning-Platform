package com.learningplatform.study.today;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.learningplatform.study.CurrentClasses;
import com.learningplatform.study.map.Exams;
import com.learningplatform.study.map.Exams.Exam;
import com.learningplatform.study.map.ModuleLists;
import com.learningplatform.study.today.Snapshot.Source;
import com.learningplatform.study.today.Snapshot.Topic;
import com.learningplatform.study.today.Snapshot.Work;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

/** Collects what the ranking needs to know about someone's current classes. */
@Repository
@RequiredArgsConstructor
class SnapshotLoader {
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;
    private final Exams exams;
    private final ModuleLists moduleLists;

    record Course(UUID id, String code, Timestamp syncedAt) {}

    private record Link(UUID owner, UUID other) {}

    private record SourceOf(UUID topicId, UUID itemId, Source source) {}

    List<Course> currentCourses(UUID userId) {
        return jdbc.sql("""
                SELECT id, code, synced_at FROM courses WHERE user_id = :user
                  AND id IN (SELECT id FROM (%s) current_classes) ORDER BY code, id
                """.formatted(CurrentClasses.SQL)).param("user", userId).param("now", Timestamp.from(clock.instant()))
                .query(Course.class).list();
    }

    Snapshot load(UUID userId, List<Course> courses) {
        if (courses.isEmpty()) {
            return new Snapshot(List.of(), List.of(), Map.of(), Set.of(), Map.of());
        }
        List<UUID> courseIds = courses.stream().map(Course::id).toList();
        Map<UUID, String> codes = courses.stream().collect(Collectors.toMap(Course::id, Course::code));
        Map<UUID, List<UUID>> topicsOfWork = links("""
                SELECT l.assignment_id AS owner, l.topic_id AS other FROM assignment_topics l
                JOIN topics t ON t.id = l.topic_id WHERE t.course_id IN (:courses)
                """, courseIds);
        List<Work> work = jdbc.sql("""
                SELECT id, course_id, name, due_at, points, score, submitted_at, missing, excused, url
                FROM assignments WHERE course_id IN (:courses)
                """).param("courses", courseIds)
                .query((row, number) -> work(row, codes, topicsOfWork)).list();

        Map<UUID, Set<String>> dismissedTopics = new HashMap<>();
        Set<UUID> dismissedWork = new HashSet<>();
        jdbc.sql("SELECT assignment_id, topic_id, reasons FROM dismissals WHERE user_id = :user").param("user", userId)
                .query(row -> {
                    UUID topic = row.getObject("topic_id", UUID.class);
                    if (topic == null) {
                        dismissedWork.add(row.getObject("assignment_id", UUID.class));
                    } else {
                        dismissedTopics.put(topic, Set.of(json.readValue(row.getString("reasons"), String[].class)));
                    }
                });
        Map<UUID, List<Exam>> examsByCourse =
                courseIds.stream().collect(Collectors.toMap(id -> id, exams::of));
        return new Snapshot(work, topics(courseIds, codes, work), examsByCourse, dismissedWork, dismissedTopics);
    }

    private Work work(ResultSet row, Map<UUID, String> codes, Map<UUID, List<UUID>> topics) throws SQLException {
        UUID id = row.getObject("id", UUID.class);
        UUID courseId = row.getObject("course_id", UUID.class);
        Instant dueAt = Optional.ofNullable(row.getTimestamp("due_at")).map(Timestamp::toInstant).orElse(null);
        return new Work(id, courseId, codes.get(courseId), row.getString("name"), dueAt,
                dueAt == null ? null : LocalDate.ofInstant(dueAt, clock.getZone()),
                row.getObject("points", Double.class), row.getObject("score", Double.class),
                row.getTimestamp("submitted_at") != null, row.getBoolean("missing"), row.getBoolean("excused"),
                row.getString("url"), topics.getOrDefault(id, List.of()));
    }

    private List<Topic> topics(List<UUID> courseIds, Map<UUID, String> codes, List<Work> work) {
        Map<UUID, List<SourceOf>> sources = jdbc.sql("""
                SELECT s.topic_id, r.item_id, s.pages, COALESCE(f.name, p.title) AS title, COALESCE(f.url, p.url) AS url
                FROM topic_sources s JOIN item_readings r ON r.id = s.reading_id
                LEFT JOIN course_files f ON r.kind = 'FILE' AND f.id = r.item_id
                LEFT JOIN pages p ON r.kind = 'PAGE' AND p.id = r.item_id
                WHERE r.course_id IN (:courses) AND COALESCE(f.id, p.id) IS NOT NULL ORDER BY title, r.item_id
                """).param("courses", courseIds).query((row, number) -> new SourceOf(
                        row.getObject("topic_id", UUID.class), row.getObject("item_id", UUID.class),
                        new Source(row.getString("title"), List.of(json.readValue(row.getString("pages"), Integer[].class)),
                                row.getString("url")))).list().stream()
                .collect(Collectors.groupingBy(SourceOf::topicId));
        Map<UUID, List<UUID>> tips = links("""
                SELECT l.topic_id AS owner, l.tip_id AS other FROM tip_topics l JOIN tips ON tips.id = l.tip_id
                JOIN topics t ON t.id = l.topic_id
                WHERE t.course_id IN (:courses) AND tips.sorted_at IS NULL ORDER BY tips.created_at DESC
                """, courseIds);
        Map<UUID, LocalDate> taughtOn = taughtOn(courseIds, work, sources);
        return jdbc.sql("SELECT id, course_id, name FROM topics WHERE course_id IN (:courses)")
                .param("courses", courseIds).query((row, number) -> {
                    UUID id = row.getObject("id", UUID.class);
                    UUID courseId = row.getObject("course_id", UUID.class);
                    return new Topic(id, courseId, codes.get(courseId), row.getString("name"), taughtOn.get(id),
                            sources.getOrDefault(id, List.of()).stream().map(SourceOf::source).toList(),
                            tips.getOrDefault(id, List.of()));
                }).list();
    }

    /** Canvas doesn't say when a topic was taught, so this is the first deadline in its module or of work that uses it. */
    private Map<UUID, LocalDate> taughtOn(List<UUID> courseIds, List<Work> work, Map<UUID, List<SourceOf>> sources) {
        Map<UUID, Set<UUID>> modules = new HashMap<>();
        courseIds.forEach(id -> modules.putAll(moduleLists.of(id)));
        Map<UUID, LocalDate> firstInModule = new HashMap<>();
        Map<UUID, LocalDate> taught = new HashMap<>();
        for (Work item : work) {
            if (item.dueOn() != null) {
                modules.getOrDefault(item.id(), Set.of()).forEach(module -> keepFirst(firstInModule, module, item.dueOn()));
                item.topicIds().forEach(topic -> keepFirst(taught, topic, item.dueOn()));
            }
        }
        sources.forEach((topic, places) -> places.stream()
                .map(place -> modules.getOrDefault(place.itemId(), Set.of())).flatMap(Collection::stream)
                .map(firstInModule::get).filter(Objects::nonNull).min(LocalDate::compareTo)
                .ifPresent(day -> taught.put(topic, day)));
        return taught;
    }

    private static void keepFirst(Map<UUID, LocalDate> days, UUID key, LocalDate day) {
        days.merge(key, day, (first, second) -> first.isBefore(second) ? first : second);
    }

    private Map<UUID, List<UUID>> links(String sql, List<UUID> courseIds) {
        return jdbc.sql(sql).param("courses", courseIds).query(Link.class).list().stream()
                .collect(Collectors.groupingBy(Link::owner, Collectors.mapping(Link::other, Collectors.toList())));
    }
}
