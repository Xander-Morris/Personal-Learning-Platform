package com.learningplatform.course;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "courses")
@Getter
@Setter
class Course extends CanvasItem {
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "canvas_origin", nullable = false)
    private String canvasOrigin;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String code;

    @Column(name = "term_name")
    private String termName;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "canvas_url", nullable = false)
    private String canvasUrl;

    @Column(name = "syllabus_html")
    private String syllabusHtml;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;
}
