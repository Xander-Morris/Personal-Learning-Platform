package com.learningplatform.course;

import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;
import static java.util.Comparator.reverseOrder;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.course.dto.CourseDetail;
import com.learningplatform.course.dto.CourseSummary;
import com.learningplatform.course.dto.DueAssignment;
import com.learningplatform.storage.FileStorage;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class CourseService {
    private static final Duration DUE_SOON = Duration.ofDays(14);

    private final CourseRepository courses;
    private final CourseModuleRepository modules;
    private final ModuleItemRepository moduleItems;
    private final AssignmentRepository assignments;
    private final PageRepository pages;
    private final AnnouncementRepository announcements;
    private final CourseFileRepository files;
    private final FileStorage storage;
    private final ApplicationEventPublisher events;

    record Download(String name, Resource contents) {}

    @Transactional
    List<CourseSummary> list(UUID userId) {
        return courses.findByUserIdOrderByCodeAscNameAsc(userId).stream()
                .map(course -> new CourseSummary(course.getId(), course.getCanvasId(), course.getName(),
                        course.getCode(), course.getTermName(), course.getCanvasUrl(), course.getSyncedAt()))
                .toList();
    }

    @Transactional
    List<DueAssignment> dueSoon(UUID userId) {
        Instant now = Instant.now();
        return assignments.findDueBetween(userId, now, now.plus(DUE_SOON));
    }

    @Transactional
    CourseDetail get(UUID userId, UUID courseId) {
        Course course = find(userId, courseId);
        return new CourseDetail(course.getId(), course.getName(), course.getCode(), course.getTermName(),
                course.getCanvasUrl(), course.getSyncedAt(), course.getSyllabusHtml(),
                modules(courseId),
                assignments.findByCourseId(courseId).stream()
                        .sorted(comparing(Assignment::getDueAt, nullsLast(naturalOrder()))
                                .thenComparing(Assignment::getName))
                        .map(item -> new CourseDetail.Assignment(item.getId(), item.getName(),
                                item.getDescriptionHtml(), item.getDueAt(), item.getPoints(), item.getUrl()))
                        .toList(),
                pages.findByCourseId(courseId).stream()
                        .sorted(comparing(Page::getTitle, String.CASE_INSENSITIVE_ORDER))
                        .map(item -> new CourseDetail.Page(item.getId(), item.getTitle(), item.getBodyHtml(),
                                item.getUrl(), item.getUpdatedAt()))
                        .toList(),
                announcements.findByCourseId(courseId).stream()
                        .sorted(comparing(Announcement::getPostedAt, nullsLast(reverseOrder())))
                        .map(item -> new CourseDetail.Announcement(item.getId(), item.getTitle(), item.getBodyHtml(),
                                item.getPostedAt(), item.getUrl()))
                        .toList(),
                files.findByCourseId(courseId).stream()
                        .sorted(comparing(CourseFile::getName, String.CASE_INSENSITIVE_ORDER))
                        .map(item -> new CourseDetail.File(item.getId(), item.getCanvasId(), item.getName(),
                                item.getContentType(), item.getSize(), item.getStorageKey() != null, item.getUrl()))
                        .toList());
    }

    private List<CourseDetail.Module> modules(UUID courseId) {
        List<CourseModule> found = modules.findByCourseId(courseId);
        Map<UUID, List<CourseDetail.ModuleItem>> items = moduleItems
                .findByModuleIdInOrderByPosition(found.stream().map(CourseModule::getId).toList()).stream()
                .collect(groupingBy(ModuleItem::getModuleId, mapping(
                        item -> new CourseDetail.ModuleItem(item.getId(), item.getTitle(), item.getType(),
                                item.getContentId(), item.getUrl(), item.getIndent()),
                        toList())));
        return found.stream().sorted(comparing(CourseModule::getPosition))
                .map(module -> new CourseDetail.Module(module.getId(), module.getName(),
                        items.getOrDefault(module.getId(), List.of())))
                .toList();
    }

    @Transactional
    Download download(UUID userId, UUID courseId, UUID fileId) {
        find(userId, courseId);
        CourseFile file = files.findById(fileId)
                .filter(found -> found.getCourseId().equals(courseId) && found.getStorageKey() != null)
                .orElseThrow(CourseService::notFound);
        return new Download(file.getName(),
                storage.open(file.getStorageKey()).orElseThrow(CourseService::notFound));
    }

    @Transactional
    void delete(UUID userId, UUID courseId) {
        Course course = find(userId, courseId);
        courses.delete(course);
        events.publishEvent(new CourseRemovedEvent(userId, course.getCanvasOrigin(), course.getCanvasId()));
        events.publishEvent(new StoredFilesRemovedEvent(userId + "/" + courseId));
    }

    /** Another account's class looks the same as one that doesn't exist. */
    private Course find(UUID userId, UUID courseId) {
        return courses.findByIdAndUserId(courseId, userId).orElseThrow(CourseService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
