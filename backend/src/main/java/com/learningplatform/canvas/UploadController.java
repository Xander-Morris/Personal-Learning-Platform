package com.learningplatform.canvas;

import java.io.IOException;
import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learningplatform.canvas.dto.FinishRequest;
import com.learningplatform.canvas.dto.ProgressRequest;
import com.learningplatform.course.dto.CourseUpload;
import com.learningplatform.course.dto.ImportResult;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** What the extension uses during a sync. SyncTokenFilter makes the sync's ID the principal's name. */
@RestController
@RequestMapping("/api/canvas/uploads")
@RequiredArgsConstructor
class UploadController {
    private final CanvasSyncService canvasSyncService;

    @PutMapping("/progress")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportProgress(Principal sync, @Valid @RequestBody ProgressRequest request) {
        canvasSyncService.reportProgress(syncId(sync), request);
    }

    @PutMapping("/courses/{canvasId}")
    ImportResult importCourse(Principal sync, @PathVariable String canvasId, @Valid @RequestBody CourseUpload upload) {
        return canvasSyncService.importCourse(syncId(sync), canvasId, upload);
    }

    /** The body is the file itself, read as it arrives so that large files don't fill the memory. */
    @PutMapping("/files/{canvasCourseId}/{canvasFileId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void storeFile(Principal sync, @PathVariable String canvasCourseId, @PathVariable String canvasFileId,
            HttpServletRequest request) throws IOException {
        canvasSyncService.storeFile(syncId(sync), canvasCourseId, canvasFileId, request.getInputStream());
    }

    @PostMapping("/finish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void finish(Principal sync, @Valid @RequestBody FinishRequest request) {
        canvasSyncService.finish(syncId(sync), request);
    }

    private static UUID syncId(Principal sync) {
        return UUID.fromString(sync.getName());
    }
}
