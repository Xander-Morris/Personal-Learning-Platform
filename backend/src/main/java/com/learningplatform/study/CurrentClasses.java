package com.learningplatform.study;

/** Which classes the site gives guidance on. The extension follows the same rule when it reads Canvas. */
public final class CurrentClasses {
    /** SQL for the IDs and owners of current classes. A switch in Settings beats the dates. Needs the parameter "now". */
    public static final String SQL = """
            SELECT c.id, c.user_id FROM courses c
            LEFT JOIN class_choices choice ON choice.user_id = c.user_id
              AND choice.canvas_origin = c.canvas_origin AND choice.canvas_id = c.canvas_id
            WHERE COALESCE(choice.included, c.ends_at >= :now, EXISTS (
              SELECT 1 FROM assignments a WHERE a.course_id = c.id
                AND a.due_at >= CAST(:now AS TIMESTAMPTZ) - INTERVAL '30 days'))
            """;

    private CurrentClasses() {}
}
