package com.hydroyura.eta.exercise.api.exercise;

import java.util.List;

public record CheckExerciseResult(
        boolean correct,
        String feedback,
        ExerciseDto exercise,
        List<Boolean> itemResults
) {
}
