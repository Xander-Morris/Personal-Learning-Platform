package com.learningplatform.study.today;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.learningplatform.study.today.Snapshot.Source;

/** What to work on, learn and review now. */
record Today(List<WorkItem> doNext, List<TopicItem> learn, List<TopicItem> review) {

    record WorkItem(UUID assignmentId, String name, String courseCode, Instant dueAt, String url, boolean missing,
            List<TopicName> topics, Source startWith) {}

    record TopicName(UUID id, String name) {}

    record TopicItem(UUID topicId, String name, String courseCode, String reason) {}
}
