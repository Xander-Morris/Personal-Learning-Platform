package com.learningplatform.canvas;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.canvas.dto.CanvasResponse;
import com.learningplatform.canvas.dto.ClassChoiceRequest;
import com.learningplatform.canvas.dto.FinishRequest;
import com.learningplatform.canvas.dto.ProgressRequest;
import com.learningplatform.canvas.dto.StartSyncRequest;
import com.learningplatform.canvas.dto.StartedSync;
import com.learningplatform.canvas.dto.SyncResponse;
import com.learningplatform.course.CourseImportService;
import com.learningplatform.course.CourseImportService.Owner;
import com.learningplatform.course.CourseRemovedEvent;
import com.learningplatform.course.dto.CourseUpload;
import com.learningplatform.course.dto.ImportResult;
import com.learningplatform.user.AccountGoneException;
import com.learningplatform.user.UserRepository;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CanvasSyncService {
    private static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

    private final CanvasConnectionRepository connections;
    private final CanvasSyncRepository syncs;
    private final ClassChoices choices;
    private final CanvasCard card;
    private final UserRepository users;
    private final CourseImportService courseImportService;
    private final ApplicationEventPublisher events;

    @Transactional
    CanvasResponse get(UUID userId) {
        return new CanvasResponse(
                connections.findByUserId(userId).map(CanvasConnection::getOrigin).orElse(null),
                syncs.findFirstByUserIdOrderByStartedAtDesc(userId).map(CanvasSyncService::response).orElse(null),
                choices.of(userId), card.isHidden(userId));
    }

    @Transactional
    SyncResponse get(UUID userId, UUID syncId) {
        return syncs.findByIdAndUserId(syncId, userId).map(CanvasSyncService::response)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    void choose(UUID userId, String canvasId, ClassChoiceRequest request) {
        if (!users.existsById(userId)) {
            throw new AccountGoneException();
        }
        choices.save(userId, request.canvasOrigin(), canvasId, request.included());
        if (request.included()) {
            events.publishEvent(new ClassSwitchedOnEvent());
        }
    }

    @Transactional
    StartedSync start(UUID userId, StartSyncRequest request) {
        if (!users.existsById(userId)) {
            throw new AccountGoneException();
        }
        Instant now = Instant.now();
        syncs.replaceRunning(userId, now);

        String origin = request.canvasOrigin().toLowerCase(Locale.ROOT);
        CanvasConnection connection = connections.findByUserId(userId).orElseGet(CanvasConnection::new);
        connection.setUserId(userId);
        connection.setOrigin(origin);
        connections.save(connection);

        String token = SyncTokens.create();
        CanvasSync sync = syncs.save(CanvasSync.builder()
                .userId(userId)
                .canvasOrigin(origin)
                .status(SyncStatus.RUNNING)
                .tokenHash(SyncTokens.hash(token))
                .startedAt(now)
                .expiresAt(now.plus(TOKEN_LIFETIME))
                .courseIds(request.courseIds().stream().distinct().toList())
                .skipped(List.of())
                .build());
        return new StartedSync(sync.getId(), token, sync.getExpiresAt());
    }

    /** A sync that is still running must not bring back a class that was removed meanwhile. */
    @EventListener
    void on(CourseRemovedEvent event) {
        syncs.findFirstByUserIdOrderByStartedAtDesc(event.userId())
                .filter(sync -> sync.getCanvasOrigin().equals(event.canvasOrigin()))
                .ifPresent(sync -> sync.setCourseIds(
                        sync.getCourseIds().stream().filter(id -> !id.equals(event.canvasId())).toList()));
    }

    /** The sync a token may upload to, if it is still running. */
    @Transactional
    Optional<UUID> authenticate(String token) {
        return syncs.findByTokenHash(SyncTokens.hash(token))
                .filter(sync -> sync.statusAt(Instant.now()) == SyncStatus.RUNNING)
                .map(CanvasSync::getId);
    }

    @Transactional
    void reportProgress(UUID syncId, ProgressRequest request) {
        CanvasSync sync = syncs.getReferenceById(syncId);
        sync.setCurrentStep(request.currentStep());
        sync.setFilesTotal(request.filesTotal());
        sync.setFilesDone(request.filesDone());
    }

    @Transactional
    void finish(UUID syncId, FinishRequest request) {
        CanvasSync sync = syncs.getReferenceById(syncId);
        sync.setStatus(request.outcome().status());
        sync.setSkipped(request.skipped());
        sync.setCurrentStep(null);
        sync.setFinishedAt(Instant.now());
        events.publishEvent(new SyncFinishedEvent(sync.getUserId()));
    }

    @Transactional
    ImportResult importCourse(UUID syncId, String canvasCourseId, CourseUpload upload) {
        CanvasSync sync = requireCourse(syncId, canvasCourseId);
        ImportResult result = courseImportService.importCourse(owner(sync), canvasCourseId, upload);
        // Counted rather than added up, so a repeated upload doesn't count twice.
        sync.setCoursesDone(courseImportService.countImportedSince(owner(sync), sync.getCourseIds(),
                sync.getStartedAt()));
        return result;
    }

    void storeFile(UUID syncId, String canvasCourseId, String canvasFileId, InputStream contents) throws IOException {
        courseImportService.storeFile(owner(requireCourse(syncId, canvasCourseId)), canvasCourseId, canvasFileId,
                contents);
    }

    private CanvasSync requireCourse(UUID syncId, String canvasCourseId) {
        return syncs.findById(syncId).filter(sync -> sync.getCourseIds().contains(canvasCourseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a class in this sync"));
    }

    private static Owner owner(CanvasSync sync) {
        return new Owner(sync.getUserId(), sync.getCanvasOrigin());
    }

    private static SyncResponse response(CanvasSync sync) {
        return new SyncResponse(sync.getId(), sync.statusAt(Instant.now()), sync.getCourseIds(),
                sync.getCourseIds().size(), sync.getCoursesDone(), sync.getFilesTotal(), sync.getFilesDone(), sync.getCurrentStep(),
                sync.getSkipped(), sync.getStartedAt(), sync.getFinishedAt());
    }
}
