package com.learningplatform.course;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ModuleItemRepository extends JpaRepository<ModuleItem, UUID> {
    @Modifying
    @Query("DELETE FROM ModuleItem i WHERE i.moduleId = :moduleId")
    void deleteByModuleId(UUID moduleId);

    boolean existsByModuleId(UUID moduleId);
}
