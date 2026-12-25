package com.hydroyura.eta.exercise.api.exercise;

import java.time.Instant;
import java.util.Objects;

/**
 * Строка витрины качества: одна последняя 👎-оценка с отображаемым названием темы.
 */
public record FeedbackBadView(ExerciseId exerciseId, String topicDisplay, ExerciseType type, Instant ratedAt) {

    public FeedbackBadView {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(topicDisplay, "topicDisplay must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(ratedAt, "ratedAt must not be null");
    }
}
