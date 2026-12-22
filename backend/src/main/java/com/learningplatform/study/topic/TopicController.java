package com.learningplatform.study.topic;

import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.learningplatform.study.model.BadAnswerException;
import com.learningplatform.study.model.ModelOfflineException;
import com.learningplatform.user.CurrentUser;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/topics/{id}")
@RequiredArgsConstructor
class TopicController {
    private final TopicService service;

    record Explanation(String explanation) {}

    @GetMapping
    TopicService.TopicPage get(Principal principal, @PathVariable UUID id) {
        return service.get(CurrentUser.id(principal), id);
    }

    /** Writes the explanation if there is none, or if the material or tips have changed since. */
    @PostMapping("/explanation")
    Explanation explain(Principal principal, @PathVariable UUID id) {
        try {
            return new Explanation(service.explain(CurrentUser.id(principal), id));
        } catch (ModelOfflineException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "There is no explanation yet, because Ollama isn’t running.", e);
        } catch (BadAnswerException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The explanation couldn’t be written.", e);
        }
    }
}
