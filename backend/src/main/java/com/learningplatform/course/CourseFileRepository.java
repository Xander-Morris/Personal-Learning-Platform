package com.learningplatform.course;

import java.util.Optional;
import java.util.UUID;

interface CourseFileRepository extends CourseContentRepository<CourseFile> {
    Optional<CourseFile> findByCourseIdAndCanvasId(UUID courseId, String canvasId);
}
