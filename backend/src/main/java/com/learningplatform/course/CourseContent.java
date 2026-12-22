package com.learningplatform.course;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

@MappedSuperclass
@Getter
@Setter
abstract class CourseContent extends CanvasItem {
    @Column(name = "course_id", nullable = false, updatable = false)
    private UUID courseId;
}
