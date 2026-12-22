package com.learningplatform.course.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Everything on a class page. The HTML has already been cleaned. */
public record CourseDetail(
        UUID id,
        String name,
        String code,
        String termName,
        String canvasUrl,
        Instant syncedAt,
        String syllabusHtml,
        List<Module> modules,
        List<Assignment> assignments,
        List<Page> pages,
        List<Announcement> announcements,
        List<File> files) {

    public record Module(UUID id, String name, List<ModuleItem> items) {}

    /** For a file, contentId is the canvasId of an entry in files. */
    public record ModuleItem(UUID id, String title, String type, String contentId, String url, int indent) {}

    public record Assignment(UUID id, String name, String descriptionHtml, Instant dueAt, Double points, String url) {}

    public record Page(UUID id, String title, String bodyHtml, String url, Instant updatedAt) {}

    public record Announcement(UUID id, String title, String bodyHtml, Instant postedAt, String url) {}

    /** Stored is false when only the details were imported, for example because Canvas had locked the file. */
    public record File(UUID id, String canvasId, String name, String contentType, long size, boolean stored,
            String url) {}
}
