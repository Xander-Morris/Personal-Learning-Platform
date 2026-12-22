package com.learningplatform.course;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;

import com.learningplatform.course.dto.DueAssignment;

interface AssignmentRepository extends CourseContentRepository<Assignment> {

    @Query("""
            SELECT new com.learningplatform.course.dto.DueAssignment(a.id, c.id, c.code, a.name, a.dueAt, a.url)
            FROM Assignment a JOIN Course c ON c.id = a.courseId
            WHERE c.userId = :userId AND a.dueAt BETWEEN :from AND :to
            ORDER BY a.dueAt, a.name
            """)
    List<DueAssignment> findDueBetween(UUID userId, Instant from, Instant to);
}
