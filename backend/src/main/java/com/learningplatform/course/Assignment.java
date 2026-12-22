package com.learningplatform.course;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "assignments")
@Getter
@Setter
class Assignment extends CourseContent {
    @Column(nullable = false)
    private String name;

    @Column(name = "description_html")
    private String descriptionHtml;

    @Column(name = "due_at")
    private Instant dueAt;

    private Double points;

    /** Null when nothing is graded yet, or when the teacher hides scores. */
    private Double score;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(nullable = false)
    private boolean missing;

    @Column(nullable = false)
    private boolean excused;

    @Column(nullable = false)
    private String url;
}
