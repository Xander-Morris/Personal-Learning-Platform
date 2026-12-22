package com.learningplatform.course;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A file's details. FileStorage holds the contents. */
@Entity
@Table(name = "course_files")
@Getter
@Setter
class CourseFile extends CourseContent {
    @Column(nullable = false)
    private String name;

    @Column(name = "content_type")
    private String contentType;

    @Column(nullable = false)
    private long size;

    /** The version Canvas has now. */
    @Column(name = "canvas_updated_at")
    private Instant canvasUpdatedAt;

    @Column(nullable = false)
    private String url;

    /** Empty until the contents have arrived. */
    @Column(name = "storage_key")
    private String storageKey;

    /** The version we hold. */
    @Column(name = "stored_updated_at")
    private Instant storedUpdatedAt;
}
