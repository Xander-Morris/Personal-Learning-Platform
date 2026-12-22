package com.learningplatform.course;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.course.dto.CourseUpload;
import com.learningplatform.course.dto.CourseUpload.ModuleItemUpload;
import com.learningplatform.course.dto.CourseUpload.ModuleUpload;
import com.learningplatform.course.dto.CourseUpload.Section;
import com.learningplatform.course.dto.ImportResult;
import com.learningplatform.storage.FileStorage;

import jakarta.transaction.Transactional;

/** Saves what the extension read from Canvas. Importing the same class again updates it. */
@Service
public class CourseImportService {
    private final CourseRepository courses;
    private final CourseModuleRepository modules;
    private final ModuleItemRepository moduleItems;
    private final AssignmentRepository assignments;
    private final PageRepository pages;
    private final AnnouncementRepository announcements;
    private final CourseFileRepository files;
    private final FileStorage storage;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final long maxFileBytes;

    CourseImportService(CourseRepository courses, CourseModuleRepository modules, ModuleItemRepository moduleItems,
            AssignmentRepository assignments, PageRepository pages, AnnouncementRepository announcements,
            CourseFileRepository files, FileStorage storage, ApplicationEventPublisher events,
            TransactionTemplate transaction, @Value("${app.storage.max-file-bytes}") long maxFileBytes) {
        this.courses = courses;
        this.modules = modules;
        this.moduleItems = moduleItems;
        this.assignments = assignments;
        this.pages = pages;
        this.announcements = announcements;
        this.files = files;
        this.storage = storage;
        this.events = events;
        this.transaction = transaction;
        this.maxFileBytes = maxFileBytes;
    }

    /** Where a class belongs: an account, and the Canvas site its IDs come from. */
    public record Owner(UUID userId, String canvasOrigin) {}

    @Transactional
    public ImportResult importCourse(Owner owner, String canvasId, CourseUpload upload) {
        String origin = owner.canvasOrigin();
        Course course = courses.findByUserIdAndCanvasOriginAndCanvasId(owner.userId(), origin, canvasId)
                .orElseGet(Course::new);
        course.setUserId(owner.userId());
        course.setCanvasOrigin(origin);
        course.setCanvasId(canvasId);
        course.setName(text(upload.name()));
        course.setCode(text(upload.code()));
        course.setTermName(text(upload.termName()));
        course.setStartsAt(upload.startsAt());
        course.setEndsAt(upload.endsAt());
        course.setCanvasUrl(Objects.requireNonNullElse(webAddress(upload.canvasUrl()), origin));
        course.setSyllabusHtml(html(upload.syllabusHtml(), origin, course.getSyllabusHtml()));
        course.setSyncedAt(Instant.now());
        courses.save(course);
        String courseUrl = course.getCanvasUrl();

        importModules(course, upload.modules());

        merge(assignments, course, upload.assignments(), Assignment::new,
                CourseUpload.AssignmentUpload::canvasId, (assignment, item) -> {
                    assignment.setName(text(item.name()));
                    assignment.setDescriptionHtml(
                            html(item.descriptionHtml(), origin, assignment.getDescriptionHtml()));
                    assignment.setDueAt(item.dueAt());
                    assignment.setPoints(item.points());
                    assignment.setScore(item.score());
                    assignment.setSubmittedAt(item.submittedAt());
                    assignment.setMissing(Boolean.TRUE.equals(item.missing()));
                    assignment.setExcused(Boolean.TRUE.equals(item.excused()));
                    assignment.setUrl(Objects.requireNonNullElse(webAddress(item.url()), courseUrl));
                });
        merge(pages, course, upload.pages(), Page::new, CourseUpload.PageUpload::canvasId, (page, item) -> {
            page.setTitle(text(item.title()));
            page.setBodyHtml(html(item.bodyHtml(), origin, page.getBodyHtml()));
            page.setUpdatedAt(item.updatedAt());
            page.setUrl(Objects.requireNonNullElse(webAddress(item.url()), courseUrl));
        });
        merge(announcements, course, upload.announcements(), Announcement::new,
                CourseUpload.AnnouncementUpload::canvasId, (announcement, item) -> {
                    announcement.setTitle(text(item.title()));
                    announcement.setBodyHtml(html(item.bodyHtml(), origin, announcement.getBodyHtml()));
                    announcement.setPostedAt(item.postedAt());
                    announcement.setUrl(Objects.requireNonNullElse(webAddress(item.url()), courseUrl));
                });
        Merged<CourseFile> merged = merge(files, course, upload.files(), CourseFile::new,
                CourseUpload.FileUpload::canvasId, (file, item) -> {
                    file.setName(text(item.name()));
                    file.setContentType(text(item.contentType()));
                    file.setSize(item.size());
                    file.setCanvasUpdatedAt(item.updatedAt());
                    file.setUrl(Objects.requireNonNullElse(webAddress(item.url()), courseUrl));
                });

        merged.removed().stream().map(CourseFile::getStorageKey).filter(Objects::nonNull)
                .forEach(key -> events.publishEvent(new StoredFilesRemovedEvent(key)));
        return new ImportResult(merged.current().stream().filter(this::isNeeded).map(CourseFile::getCanvasId).toList());
    }

    /** How many of these classes have been imported since a sync began. */
    @Transactional
    public int countImportedSince(Owner owner, Collection<String> canvasIds, Instant start) {
        return courses.countByUserIdAndCanvasOriginAndCanvasIdInAndSyncedAtGreaterThanEqual(
                owner.userId(), owner.canvasOrigin(), canvasIds, start);
    }

    /** Runs outside a transaction, so a slow upload doesn't hold on to a database connection. */
    public void storeFile(Owner owner, String canvasCourseId, String canvasFileId, InputStream contents)
            throws IOException {
        CourseFile file = courses
                .findByUserIdAndCanvasOriginAndCanvasId(owner.userId(), owner.canvasOrigin(), canvasCourseId)
                .flatMap(course -> files.findByCourseIdAndCanvasId(course.getId(), canvasFileId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        // Made only of our own IDs, because a file name from Canvas can't be trusted as a path.
        String key = owner.userId() + "/" + file.getCourseId() + "/" + file.getId();
        storage.save(key, contents, maxFileBytes);

        Instant storedVersion = file.getCanvasUpdatedAt();
        transaction.executeWithoutResult(status -> files.findById(file.getId()).ifPresentOrElse(current -> {
            current.setStorageKey(key);
            current.setStoredUpdatedAt(storedVersion);
        }, () -> storage.deleteAll(key)));
    }

    private boolean isNeeded(CourseFile file) {
        return file.getStorageKey() == null
                || !Objects.equals(file.getStoredUpdatedAt(), file.getCanvasUpdatedAt())
                || storage.open(file.getStorageKey()).isEmpty();
    }

    private void importModules(Course course, Section<ModuleUpload> section) {
        Merged<CourseModule> merged = merge(modules, course, section, CourseModule::new, ModuleUpload::canvasId,
                (module, item) -> {
                    module.setName(text(item.name()));
                    module.setPosition(item.position());
                });

        Map<String, UUID> moduleIds = merged.current().stream()
                .collect(Collectors.toMap(CourseModule::getCanvasId, CourseModule::getId));
        modules.flush();
        for (ModuleUpload module : byId(section.items(), ModuleUpload::canvasId).values()) {
            UUID moduleId = moduleIds.get(module.canvasId());
            // A partly read list must not replace a fuller one.
            if (!module.itemsComplete() && moduleItems.existsByModuleId(moduleId)) {
                continue;
            }
            // Nothing else refers to these rows, so replacing them is simpler than comparing them.
            moduleItems.deleteByModuleId(moduleId);
            moduleItems.saveAll(byId(module.items(), ModuleItemUpload::canvasId).values().stream()
                    .map(item -> moduleItem(moduleId, item)).toList());
        }
    }

    private static ModuleItem moduleItem(UUID moduleId, ModuleItemUpload upload) {
        ModuleItem item = new ModuleItem();
        item.setModuleId(moduleId);
        item.setCanvasId(upload.canvasId());
        item.setTitle(text(upload.title()));
        item.setType(text(upload.type()));
        item.setContentId(text(upload.contentId()));
        item.setUrl(webAddress(upload.url()));
        item.setPosition(upload.position());
        item.setIndent(upload.indent());
        return item;
    }

    private record Merged<T>(List<T> current, List<T> removed) {}

    /** Updates known items and adds new ones. Items missing from the upload go only if it was the whole list. */
    private static <T extends CourseContent, U> Merged<T> merge(CourseContentRepository<T> repository, Course course,
            Section<U> section, Supplier<T> create, Function<U, String> id, BiConsumer<T, U> update) {
        Map<String, T> existing = new HashMap<>();
        repository.findByCourseId(course.getId()).forEach(item -> existing.put(item.getCanvasId(), item));

        List<T> current = byId(section.items(), id).entrySet().stream().map(entry -> {
            T item = existing.remove(entry.getKey());
            if (item == null) {
                item = create.get();
                item.setCanvasId(entry.getKey());
                item.setCourseId(course.getId());
            }
            update.accept(item, entry.getValue());
            return item;
        }).toList();
        repository.saveAll(current);

        List<T> removed = section.complete() ? List.copyOf(existing.values()) : List.of();
        repository.deleteAll(removed);
        return new Merged<>(current, removed);
    }

    /** Canvas can list the same thing twice. The last one wins. */
    private static <U> Map<String, U> byId(List<U> items, Function<U, String> id) {
        return items.stream().collect(Collectors.toMap(id, Function.identity(), (first, last) -> last));
    }

    /** Null means Canvas didn't show it this time, so what we have stays. */
    private static String html(String html, String canvasOrigin, String earlier) {
        return html == null ? earlier : HtmlCleaner.clean(text(html), canvasOrigin);
    }

    /** PostgreSQL can't store the NUL character. */
    private static String text(String value) {
        return value == null ? null : value.replace("\0", "");
    }

    /** Our pages link to these addresses, so anything like "javascript:" must not get through. */
    private static String webAddress(String url) {
        return url != null && url.matches("(?i)https?://\\S+") ? text(url) : null;
    }
}
