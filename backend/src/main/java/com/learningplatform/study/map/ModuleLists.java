package com.learningplatform.study.map;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/** Which modules of a class list a file, page or assignment. */
@Repository
@RequiredArgsConstructor
public class ModuleLists {
    private final JdbcClient jdbc;

    private record ModuleOf(UUID itemId, UUID moduleId) {}

    /** Module IDs by the ID of the file, page or assignment. */
    public Map<UUID, Set<UUID>> of(UUID courseId) {
        // Canvas lists quizzes and discussions under IDs of their own, so those are found by their title.
        return jdbc.sql("""
                WITH listed AS (
                  SELECT i.type, i.content_id, i.title, m.id AS module_id FROM module_items i
                  JOIN course_modules m ON m.id = i.module_id WHERE m.course_id = :course
                )
                SELECT f.id AS item_id, l.module_id FROM course_files f JOIN listed l
                  ON l.type = 'File' AND l.content_id = f.canvas_id WHERE f.course_id = :course
                UNION SELECT p.id, l.module_id FROM pages p JOIN listed l
                  ON l.type = 'Page' AND l.content_id = p.canvas_id WHERE p.course_id = :course
                UNION SELECT a.id, l.module_id FROM assignments a JOIN listed l
                  ON l.type = 'Assignment' AND l.content_id = a.canvas_id
                  OR l.type IN ('Quiz', 'Discussion') AND l.title = a.name WHERE a.course_id = :course
                """).param("course", courseId).query(ModuleOf.class).list().stream()
                .collect(Collectors.groupingBy(ModuleOf::itemId,
                        Collectors.mapping(ModuleOf::moduleId, Collectors.toCollection(TreeSet::new))));
    }
}
