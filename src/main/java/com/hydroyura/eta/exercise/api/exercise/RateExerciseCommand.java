package com.hydroyura.eta.exercise.api.exercise;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Objects;

/**
 * Команда оценки упражнения: какое упражнение, кем и как оценено.
 */
public record RateExerciseCommand(ExerciseId exerciseId, TeacherId teacherId, FeedbackRating rating) {

    public RateExerciseCommand {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(teacherId, "teacherId must not be null");
        Objects.requireNonNull(rating, "rating must not be null");
    }
}
