package com.hydroyura.eta.exercise.api.exercise;

import java.util.Objects;

/**
 * Результат оценки упражнения: сохранённая оценка, тип упражнения (для тега метрики) и признак
 * реального изменения (при повторе той же оценки — {@code false}).
 */
public record RateExerciseResult(FeedbackRating rating, ExerciseType type, boolean changed) {

    public RateExerciseResult {
        Objects.requireNonNull(rating, "rating must not be null");
        Objects.requireNonNull(type, "type must not be null");
    }
}
