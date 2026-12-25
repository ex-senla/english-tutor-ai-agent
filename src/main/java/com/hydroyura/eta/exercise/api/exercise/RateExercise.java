package com.hydroyura.eta.exercise.api.exercise;

/**
 * Публичный порт оценки сгенерированного упражнения преподавателем.
 */
public interface RateExercise {

    RateExerciseResult execute(RateExerciseCommand command);
}
