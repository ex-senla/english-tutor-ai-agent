package com.hydroyura.eta.exercise.domain.interactive;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import java.time.Instant;
import java.util.Optional;

public interface InteractiveExerciseRepository {

    InteractiveExercise save(InteractiveExercise exercise);

    Optional<InteractiveExercise> findById(InteractiveExerciseId id);

    Optional<InteractiveExercise> findByTokenHash(String tokenHash);

    /**
     * Возвращает активную (неистёкшую по TTL) публикацию указанной версии упражнения, если она
     * есть. Используется guard'ом идемпотентности публикации (одна активная ссылка на
     * {@code exerciseId}).
     */
    Optional<InteractiveExercise> findActiveByExerciseId(ExerciseId exerciseId, Instant now);
}
