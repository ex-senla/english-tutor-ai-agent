package com.hydroyura.eta.exercise.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface InteractiveExerciseDataRepository extends JpaRepository<InteractiveExerciseJpa, UUID> {

    Optional<InteractiveExerciseJpa> findByTokenHash(String tokenHash);

    Optional<InteractiveExerciseJpa> findFirstByExerciseIdAndExpiresAtAfterOrderByCreatedAtDesc(
            UUID exerciseId, Instant now);
}
