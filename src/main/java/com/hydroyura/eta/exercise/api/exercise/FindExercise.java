package com.hydroyura.eta.exercise.api.exercise;

import java.util.Optional;

/**
 * Read-порт поиска упражнения по идентификатору для других модулей (chatbot).
 */
public interface FindExercise {

    Optional<ExerciseDto> findById(ExerciseId id);
}
