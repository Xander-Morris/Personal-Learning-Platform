package com.learningplatform.course;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.UUID;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learningplatform.course.dto.CourseDetail;
import com.learningplatform.course.dto.CourseSummary;
import com.learningplatform.course.dto.DueAssignment;
import com.learningplatform.user.CurrentUser;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
class CourseController {
    private final CourseService courseService;

    @GetMapping
    List<CourseSummary> list(Principal principal) {
        return courseService.list(CurrentUser.id(principal));
    }

    @GetMapping("/due-soon")
    List<DueAssignment> dueSoon(Principal principal) {
        return courseService.dueSoon(CurrentUser.id(principal));
    }

    @GetMapping("/{id}")
    CourseDetail get(Principal principal, @PathVariable UUID id) {
        return courseService.get(CurrentUser.id(principal), id);
    }

    /** Always a download, never shown in the browser: a file from a class could contain scripts. */
    @GetMapping("/{id}/files/{fileId}")
    ResponseEntity<Resource> download(Principal principal, @PathVariable UUID id, @PathVariable UUID fileId) {
        CourseService.Download download = courseService.download(CurrentUser.id(principal), id, fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(download.name(), StandardCharsets.UTF_8).build().toString())
                .body(download.contents());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id) {
        courseService.delete(CurrentUser.id(principal), id);
    }
}
