package com.learningplatform.course;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** One line in a module, usually pointing to a file, page or assignment. */
@Entity
@Table(name = "module_items")
@Getter
@Setter
class ModuleItem extends CanvasItem {
    @Column(name = "module_id", nullable = false)
    private UUID moduleId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String type;

    @Column(name = "content_id")
    private String contentId;

    private String url;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private int indent;
}
