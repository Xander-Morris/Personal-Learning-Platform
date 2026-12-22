package com.learningplatform.course;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

/** Anything copied from Canvas: it has our ID and Canvas's. */
@MappedSuperclass
@Getter
@Setter
abstract class CanvasItem {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "canvas_id", nullable = false, updatable = false)
    private String canvasId;
}
