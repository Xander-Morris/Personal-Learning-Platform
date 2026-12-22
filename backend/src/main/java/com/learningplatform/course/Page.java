package com.learningplatform.course;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "pages")
@Getter
@Setter
class Page extends CourseContent {
    @Column(nullable = false)
    private String title;

    @Column(name = "body_html")
    private String bodyHtml;

    @Column(nullable = false)
    private String url;

    @Column(name = "updated_at")
    private Instant updatedAt;
}
