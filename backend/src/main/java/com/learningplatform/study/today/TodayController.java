package com.learningplatform.study.today;

import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.user.CurrentUser;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/today")
@RequiredArgsConstructor
class TodayController {
    private final TodayService service;

    record DismissalRequest(UUID assignmentId, UUID topicId) {}

    record Dismissal(UUID id) {}

    @GetMapping
    TodayService.Page get(Principal principal) {
        return service.get(CurrentUser.id(principal));
    }

    /** "I've done this" for an assignment, "I know this" for a topic. */
    @PostMapping("/dismissals")
    @ResponseStatus(HttpStatus.CREATED)
    Dismissal dismiss(Principal principal, @RequestBody DismissalRequest request) {
        if ((request.assignmentId() == null) == (request.topicId() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give an assignment or a topic");
        }
        UUID userId = CurrentUser.id(principal);
        return new Dismissal(request.topicId() == null ? service.dismissWork(userId, request.assignmentId())
                : service.dismissTopic(userId, request.topicId()));
    }

    @DeleteMapping("/dismissals/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void undo(Principal principal, @PathVariable UUID id) {
        service.undo(CurrentUser.id(principal), id);
    }
}
