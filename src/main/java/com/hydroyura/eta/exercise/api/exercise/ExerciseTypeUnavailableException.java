package com.hydroyura.eta.exercise.api.exercise;

public class ExerciseTypeUnavailableException extends ExerciseGenerationException {

    public ExerciseTypeUnavailableException(ExerciseType type) {
        super("Exercise type is unavailable for generation: " + type.name());
    }
}
