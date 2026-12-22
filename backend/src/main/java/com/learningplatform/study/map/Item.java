package com.learningplatform.study.map;

import java.util.UUID;

/** Something from Canvas that the model should read. The version changes whenever its contents do. */
public record Item(UUID userId, UUID courseId, Kind kind, UUID itemId, String title, String version) {

    public enum Kind {
        FILE, PAGE, SYLLABUS, ANNOUNCEMENT, ASSIGNMENT;

        /** Files and pages teach. The others are only searched for exam dates, or their admin would become topics. */
        boolean hasTopics() {
            return this == FILE || this == PAGE;
        }
    }
}
