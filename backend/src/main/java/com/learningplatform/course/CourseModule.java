package com.learningplatform.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A module: Canvas's name for a week, unit or topic. */
@Entity
@Table(name = "course_modules")
@Getter
@Setter
class CourseModule extends CourseContent {
    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int position;
}
