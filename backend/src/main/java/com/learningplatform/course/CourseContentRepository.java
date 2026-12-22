package com.learningplatform.course;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

@NoRepositoryBean
interface CourseContentRepository<T extends CourseContent> extends JpaRepository<T, UUID> {
    List<T> findByCourseId(UUID courseId);
}
