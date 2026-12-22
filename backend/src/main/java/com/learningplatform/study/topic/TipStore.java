package com.learningplatform.study.topic;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.learningplatform.study.CurrentClasses;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
class TipStore {
    private final JdbcClient jdbc;
    private final Clock clock;

    record TopicName(UUID id, String name) {}

    /** "matched" says that the model has looked, even if it found nothing. */
    record Tip(UUID id, String text, List<TopicName> topics, boolean matched, boolean sorted) {}

    record NewTip(UUID id, UUID userId, String text) {}

    record Candidate(UUID id, String name) {}

    private record Row(UUID id, String text, boolean matched, boolean sorted) {}

    private record TopicOfTip(UUID tipId, UUID id, String name) {}

    /** Newest first. */
    List<Tip> of(UUID userId) {
        Map<UUID, List<TopicName>> topics = jdbc.sql("""
                SELECT l.tip_id, t.id, t.name FROM tip_topics l JOIN topics t ON t.id = l.topic_id
                JOIN tips ON tips.id = l.tip_id WHERE tips.user_id = :user ORDER BY t.name
                """).param("user", userId).query(TopicOfTip.class).list().stream()
                .collect(Collectors.groupingBy(TopicOfTip::tipId,
                        Collectors.mapping(topic -> new TopicName(topic.id(), topic.name()), Collectors.toList())));
        return jdbc.sql("""
                SELECT id, text, matched_at IS NOT NULL AS matched, sorted_at IS NOT NULL AS sorted FROM tips
                WHERE user_id = :user ORDER BY created_at DESC, id
                """).param("user", userId).query(Row.class).list().stream()
                .map(row -> new Tip(row.id(), row.text(), topics.getOrDefault(row.id(), List.of()), row.matched(),
                        row.sorted())).toList();
    }

    /** With a topic, there is nothing left to look up. Empty when the topic isn't this person's. */
    @Transactional
    Optional<UUID> add(UUID userId, String text, UUID topicId) {
        if (topicId != null && jdbc.sql("""
                SELECT 1 FROM topics t JOIN courses c ON c.id = t.course_id WHERE t.id = :topic AND c.user_id = :user
                """).param("topic", topicId).param("user", userId).query(Integer.class).optional().isEmpty()) {
            return Optional.empty();
        }
        Timestamp now = now();
        Optional<UUID> id = jdbc.sql("""
                INSERT INTO tips (id, user_id, text, matched_at, created_at, on_topic_page)
                SELECT gen_random_uuid(), id, :text, CAST(:matched AS TIMESTAMPTZ), :now, :placed FROM users WHERE id = :user
                RETURNING id
                """).param("text", text).param("matched", topicId == null ? null : now).param("now", now)
                .param("placed", topicId != null).param("user", userId).query(UUID.class).optional();
        if (id.isPresent() && topicId != null) {
            link(id.get(), List.of(topicId));
        }
        return id;
    }

    /** The new text may be about something else, unless the tip was written on a topic's page. */
    @Transactional
    boolean changeText(UUID userId, UUID id, String text) {
        jdbc.sql("""
                DELETE FROM tip_topics WHERE tip_id IN (
                  SELECT id FROM tips WHERE id = :id AND user_id = :user AND text <> :text AND NOT on_topic_page)
                """).param("text", text).param("id", id).param("user", userId).update();
        return jdbc.sql("""
                UPDATE tips SET text = :text, matched_at = CASE WHEN text = :text OR on_topic_page THEN matched_at END
                WHERE id = :id AND user_id = :user
                """).param("text", text).param("id", id).param("user", userId).update() > 0;
    }

    boolean setSorted(UUID userId, UUID id, boolean sorted) {
        return jdbc.sql("UPDATE tips SET sorted_at = CAST(:at AS TIMESTAMPTZ) WHERE id = :id AND user_id = :user")
                .param("at", sorted ? now() : null).param("id", id).param("user", userId).update() > 0;
    }

    boolean delete(UUID userId, UUID id) {
        return jdbc.sql("DELETE FROM tips WHERE id = :id AND user_id = :user").param("id", id).param("user", userId)
                .update() > 0;
    }

    /** Only of people who have topics to match, and haven't paused the model. */
    Optional<NewTip> nextNew() {
        return jdbc.sql("""
                SELECT id, user_id, text FROM tips WHERE matched_at IS NULL AND sorted_at IS NULL
                  AND user_id IN (SELECT c.user_id FROM topics t JOIN (%s) c ON c.id = t.course_id)
                  AND user_id NOT IN (SELECT user_id FROM study_settings WHERE paused)
                ORDER BY created_at, id LIMIT 1
                """.formatted(CurrentClasses.SQL)).param("now", now()).query(NewTip.class).optional();
    }

    List<Candidate> candidates(UUID userId) {
        return jdbc.sql("""
                SELECT t.id, t.name FROM topics t JOIN (%s) c ON c.id = t.course_id
                JOIN courses ON courses.id = c.id WHERE c.user_id = :user ORDER BY courses.code, t.name
                """.formatted(CurrentClasses.SQL)).param("now", now()).param("user", userId)
                .query(Candidate.class).list();
    }

    /** Leaves out a tip that was edited while the model was answering. */
    @Transactional
    void saveMatch(NewTip tip, Collection<UUID> topicIds) {
        if (jdbc.sql("UPDATE tips SET matched_at = :now WHERE id = :id AND text = :text").param("now", now())
                .param("id", tip.id()).param("text", tip.text()).update() > 0) {
            link(tip.id(), topicIds);
        }
    }

    private void link(UUID tipId, Collection<UUID> topicIds) {
        if (!topicIds.isEmpty()) {
            jdbc.sql("""
                    INSERT INTO tip_topics (tip_id, topic_id) SELECT :tip, id FROM topics WHERE id IN (:topics)
                    ON CONFLICT DO NOTHING
                    """).param("tip", tipId).param("topics", topicIds).update();
        }
    }

    void forgetFailedMatches(UUID userId) {
        jdbc.sql("""
                UPDATE tips SET matched_at = NULL WHERE user_id = :user AND sorted_at IS NULL
                  AND NOT EXISTS (SELECT 1 FROM tip_topics WHERE tip_id = tips.id)
                """).param("user", userId).update();
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
