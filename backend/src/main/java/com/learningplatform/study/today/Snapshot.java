package com.learningplatform.study.today;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.learningplatform.study.map.Exams.Exam;

/** What the ranking looks at: all current classes of one person. Days are in the time zone of this computer. */
record Snapshot(List<Work> work, List<Topic> topics, Map<UUID, List<Exam>> exams, Set<UUID> dismissedWork,
        Map<UUID, Set<String>> dismissedTopics) {

    record Work(UUID id, UUID courseId, String courseCode, String name, Instant dueAt, LocalDate dueOn, Double points,
            Double score, boolean submitted, boolean missing, boolean excused, String url, List<UUID> topicIds) {}

    /** The day it was first taught is empty when nothing in Canvas tells. */
    record Topic(UUID id, UUID courseId, String courseCode, String name, LocalDate taughtOn, List<Source> sources,
            List<UUID> activeTips) {}

    record Source(String title, List<Integer> pages, String url) {}
}
