package com.learningplatform.canvas;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface CanvasConnectionRepository extends JpaRepository<CanvasConnection, UUID> {
    Optional<CanvasConnection> findByUserId(UUID userId);
}
