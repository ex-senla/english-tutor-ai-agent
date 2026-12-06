package com.hydroyura.eta.exercise.api.exercise;

import java.util.List;
import java.util.Objects;

public record CheckExerciseCommand(
        ExerciseId exerciseId,
        List<String> answers
) {

    public CheckExerciseCommand {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(answers, "answers must not be null");
        answers = List.copyOf(answers);
    }
}
