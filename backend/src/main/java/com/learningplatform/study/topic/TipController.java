package com.learningplatform.study.topic;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.study.ReadingWakeEvent;
import com.learningplatform.study.topic.TipStore.Tip;
import com.learningplatform.user.CurrentUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/** What someone finds hard, in their own words. */
@RestController
@RequestMapping("/api/tips")
@RequiredArgsConstructor
class TipController {
    private static final int MAX_LENGTH = 500;

    private final TipStore store;
    private final ApplicationEventPublisher events;

    record TipRequest(@NotBlank @Size(max = MAX_LENGTH) String text, UUID topicId) {}

    /** What is left out stays as it is. */
    record TipChange(@Pattern(regexp = "(?s).*\\S.*", message = "Write something") @Size(max = MAX_LENGTH) String text,
            Boolean sorted) {}

    record CreatedTip(UUID id) {}

    @GetMapping
    List<Tip> list(Principal principal) {
        return store.of(CurrentUser.id(principal));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedTip add(Principal principal, @Valid @RequestBody TipRequest request) {
        UUID id = store.add(CurrentUser.id(principal), clean(request.text()), request.topicId())
                .orElseThrow(TipController::notFound);
        events.publishEvent(new ReadingWakeEvent());
        return new CreatedTip(id);
    }

    @PatchMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void change(Principal principal, @PathVariable UUID id, @Valid @RequestBody TipChange change) {
        UUID userId = CurrentUser.id(principal);
        if (change.text() != null && !store.changeText(userId, id, clean(change.text()))
                || change.sorted() != null && !store.setSorted(userId, id, change.sorted())) {
            throw notFound();
        }
        events.publishEvent(new ReadingWakeEvent());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id) {
        if (!store.delete(CurrentUser.id(principal), id)) {
            throw notFound();
        }
    }

    /** PostgreSQL can't store the NUL character. */
    private static String clean(String text) {
        return text.replace("\0", "").strip();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
