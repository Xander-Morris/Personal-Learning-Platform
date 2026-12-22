package com.learningplatform.course;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "announcements")
@Getter
@Setter
class Announcement extends CourseContent {
    @Column(nullable = false)
    private String title;

    @Column(name = "body_html")
    private String bodyHtml;

    @Column(name = "posted_at")
    private Instant postedAt;

    @Column(nullable = false)
    private String url;
}
