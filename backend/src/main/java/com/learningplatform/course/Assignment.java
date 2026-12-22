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

    @Column(nullable = false)
    private String url;
}
