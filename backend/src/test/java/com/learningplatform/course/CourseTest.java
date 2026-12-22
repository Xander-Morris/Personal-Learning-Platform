package com.learningplatform.course;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.learningplatform.ApiTest;

/** Uploads a small class the way the extension does. */
abstract class CourseTest extends ApiTest {

    /** Each section is the inside of a JSON array, and "complete" applies to all of them. */
    protected static String course(boolean complete, String assignments, String files) {
        return """
                {"name": "Calculus", "code": "MAT 265", "termName": "Spring",
                 "canvasUrl": "https://canvas.example.edu/courses/1",
                 "syllabusHtml": "<p>Welcome</p><script>alert(1)</script>",
                 "modules": {"complete": %1$s, "items": [
                   {"canvasId": "20", "name": "Week 2", "position": 2, "itemsComplete": true, "items": []},
                   {"canvasId": "10", "name": "Week 1", "position": 1, "itemsComplete": true, "items": [
                     {"canvasId": "102", "title": "Homework", "type": "Assignment", "contentId": "5",
                      "url": "https://canvas.example.edu/b", "position": 2, "indent": 1},
                     {"canvasId": "101", "title": "Slides", "type": "File", "contentId": "7",
                      "url": "javascript:alert(1)", "position": 1, "indent": 0}]}]},
                 "assignments": {"complete": %1$s, "items": [%2$s]},
                 "pages": {"complete": %1$s, "items": [
                   {"canvasId": "8", "title": "Notes", "bodyHtml": "<p>Limits</p>",
                    "url": "https://canvas.example.edu/courses/1/pages/notes", "updatedAt": null}]},
                 "announcements": {"complete": %1$s, "items": [
                   {"canvasId": "9", "title": "Hello\\u0000", "bodyHtml": null, "postedAt": "2026-12-01T10:00:00Z",
                    "url": "https://canvas.example.edu/courses/1/discussion_topics/9"}]},
                 "files": {"complete": %1$s, "items": [%3$s]}}
                """.formatted(complete, assignments, files);
    }

    protected static String assignment(String id, String name, String dueAt) {
        return """
                {"canvasId": "%s", "name": "%s", "descriptionHtml": null, "dueAt": %s, "points": 10.5,
                 "url": "https://canvas.example.edu/courses/1/assignments/%s"}
                """.formatted(id, name, dueAt == null ? "null" : '"' + dueAt + '"', id);
    }

    protected static String file(String id, String name, String updatedAt) {
        return """
                {"canvasId": "%s", "name": "%s", "contentType": "application/pdf", "size": 6, "updatedAt": "%s",
                 "url": "https://canvas.example.edu/courses/1/files/%s"}
                """.formatted(id, name, updatedAt, id);
    }

    protected ResultActions uploadCourse(Sync sync, String canvasId, String json) throws Exception {
        return upload(sync, put("/api/canvas/uploads/courses/" + canvasId), json);
    }

    protected List<String> filesNeeded(Sync sync, String json) throws Exception {
        return JsonPath.read(uploadCourse(sync, "1", json).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.filesNeeded");
    }

    protected ResultActions uploadFile(Sync sync, String canvasFileId, String contents) throws Exception {
        return perform(put("/api/canvas/uploads/files/1/" + canvasFileId)
                .header("Authorization", "Bearer " + sync.token())
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(contents));
    }
}
