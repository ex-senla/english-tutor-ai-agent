package com.hydroyura.eta.exercise.api.exercise;

import java.util.Objects;

/**
 * Строка агрегата витрины качества: число 👍 и 👎 по теме и типу упражнения.
 */
public record FeedbackAggregateView(String topicDisplay, ExerciseType type, long good, long bad) {

    public FeedbackAggregateView {
        Objects.requireNonNull(topicDisplay, "topicDisplay must not be null");
        Objects.requireNonNull(type, "type must not be null");
    }
}
