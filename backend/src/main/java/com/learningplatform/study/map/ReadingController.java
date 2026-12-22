package com.learningplatform.study.map;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learningplatform.study.ReadingWakeEvent;
import com.learningplatform.user.CurrentUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/** How far the model is with reading, and the pause button. */
@RestController
@RequestMapping("/api/reading")
@RequiredArgsConstructor
class ReadingController {
    record Reading(int left, int failed, List<String> skipped, boolean paused, boolean offline) {}

    record PauseRequest(@NotNull Boolean paused) {}

    private final StudyStore store;
    private final ReadingWorker worker;
    private final ApplicationEventPublisher events;

    @GetMapping
    Reading get(Principal principal) {
        UUID userId = CurrentUser.id(principal);
        return new Reading(store.countUnread(userId), store.countFailed(userId), store.filesWithoutText(userId),
                store.isPaused(userId), worker.isOffline());
    }

    @PutMapping("/paused")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void pause(Principal principal, @Valid @RequestBody PauseRequest request) {
        store.setPaused(CurrentUser.id(principal), request.paused());
        if (!request.paused()) {
            events.publishEvent(new ReadingWakeEvent());
        }
    }
}
