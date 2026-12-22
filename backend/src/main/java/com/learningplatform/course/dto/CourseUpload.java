package com.learningplatform.course.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * A whole class, as the extension sends it. The same shape is in extension/src/canvas/upload.ts.
 * HTML is null when Canvas didn't show it, for example because a page is locked. We then keep our copy.
 */
public record CourseUpload(
        @NotNull String name,
        @NotNull String code,
        String termName,
        Instant startsAt,
        Instant endsAt,
        @NotNull String canvasUrl,
        String syllabusHtml,
        @NotNull @Valid Section<ModuleUpload> modules,
        @NotNull @Valid Section<AssignmentUpload> assignments,
        @NotNull @Valid Section<PageUpload> pages,
        @NotNull @Valid Section<AnnouncementUpload> announcements,
        @NotNull @Valid Section<FileUpload> files) {

    /** Complete means Canvas gave us the whole list, so anything missing from it was removed there. */
    public record Section<T>(boolean complete, @NotNull List<@NotNull @Valid T> items) {}

    public record ModuleUpload(
            @NotBlank @Size(max = 64) String canvasId,
            @NotNull String name,
            int position,
            boolean itemsComplete,
            @NotNull List<@NotNull @Valid ModuleItemUpload> items) {}

    public record ModuleItemUpload(
            @NotBlank @Size(max = 64) String canvasId,
            @NotNull String title,
            @NotNull @Size(max = 50) String type,
            @Size(max = 64) String contentId,
            String url,
            int position,
            int indent) {}

    public record AssignmentUpload(
            @NotBlank @Size(max = 64) String canvasId,
            @NotNull String name,
            String descriptionHtml,
            Instant dueAt,
            Double points,
            Double score,
            Instant submittedAt,
            Boolean missing,
            Boolean excused,
            String url) {}

    public record PageUpload(
            @NotBlank @Size(max = 64) String canvasId,
            @NotNull String title,
            String bodyHtml,
            String url,
            Instant updatedAt) {}

    public record AnnouncementUpload(
            @NotBlank @Size(max = 64) String canvasId,
            @NotNull String title,
            String bodyHtml,
            Instant postedAt,
            String url) {}

    public record FileUpload(
            @NotBlank @Size(max = 64) String canvasId,
            @NotNull String name,
            String contentType,
            @PositiveOrZero long size,
            Instant updatedAt,
            String url) {}
}
