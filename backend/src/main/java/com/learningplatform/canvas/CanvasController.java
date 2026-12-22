package com.learningplatform.canvas;

import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learningplatform.canvas.dto.CanvasResponse;
import com.learningplatform.canvas.dto.CardRequest;
import com.learningplatform.canvas.dto.ClassChoiceRequest;
import com.learningplatform.canvas.dto.StartSyncRequest;
import com.learningplatform.canvas.dto.StartedSync;
import com.learningplatform.canvas.dto.SyncResponse;
import com.learningplatform.user.CurrentUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;

/** What the website uses to start and follow a sync. */
@RestController
@RequestMapping("/api/canvas")
@RequiredArgsConstructor
class CanvasController {
    private final CanvasSyncService canvasSyncService;
    private final CanvasCard card;

    @GetMapping
    CanvasResponse get(Principal principal) {
        return canvasSyncService.get(CurrentUser.id(principal));
    }

    @PostMapping("/syncs")
    @ResponseStatus(HttpStatus.CREATED)
    StartedSync start(Principal principal, @Valid @RequestBody StartSyncRequest request) {
        return canvasSyncService.start(CurrentUser.id(principal), request);
    }

    @PutMapping("/choices/{canvasId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void choose(Principal principal,
            @PathVariable @Pattern(regexp = "[0-9~]{1,64}", message = "Not a Canvas ID") String canvasId,
            @Valid @RequestBody ClassChoiceRequest request) {
        canvasSyncService.choose(CurrentUser.id(principal), canvasId, request);
    }

    @PutMapping("/card")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hideCard(Principal principal, @Valid @RequestBody CardRequest request) {
        card.setHidden(CurrentUser.id(principal), request.hidden());
    }

    @GetMapping("/syncs/{id}")
    SyncResponse getSync(Principal principal, @PathVariable UUID id) {
        return canvasSyncService.get(CurrentUser.id(principal), id);
    }
}
