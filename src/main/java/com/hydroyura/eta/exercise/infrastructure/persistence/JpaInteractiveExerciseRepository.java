package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaInteractiveExerciseRepository implements InteractiveExerciseRepository {

    private final InteractiveExerciseDataRepository dataRepository;

    private final InteractiveExerciseJpaMapper mapper = new InteractiveExerciseJpaMapper();

    private final EntityManager entityManager;

    public JpaInteractiveExerciseRepository(InteractiveExerciseDataRepository dataRepository,
            EntityManager entityManager) {
        this.dataRepository = dataRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public InteractiveExercise save(InteractiveExercise exercise) {
        var id = exercise.getId().value();
        var existing = dataRepository.findById(id);
        if (existing.isEmpty()) {
            entityManager.persist(mapper.toEntity(exercise));
        } else {
            mapper.sync(existing.get(), exercise);
        }
        return exercise;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InteractiveExercise> findById(InteractiveExerciseId id) {
        return dataRepository.findById(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InteractiveExercise> findByTokenHash(String tokenHash) {
        return dataRepository.findByTokenHash(tokenHash).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InteractiveExercise> findActiveByExerciseId(ExerciseId exerciseId, Instant now) {
        return dataRepository
                .findFirstByExerciseIdAndExpiresAtAfterOrderByCreatedAtDesc(exerciseId.value(), now)
                .map(mapper::toDomain);
    }
}
