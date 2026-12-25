package com.hydroyura.eta.exercise.api.exercise;

import java.util.List;
import java.util.Objects;

/**
 * Read-модель витрины качества упражнений: последние 👎-оценки (≤ 10), их общее число в БД и
 * полный агрегат по темам и типам (обрезку до top-10 выполняет представление).
 */
public record ExerciseFeedbackOverview(List<FeedbackBadView> recentBad, long totalBad,
        List<FeedbackAggregateView> aggregates) {

    public ExerciseFeedbackOverview {
        Objects.requireNonNull(recentBad, "recentBad must not be null");
        Objects.requireNonNull(aggregates, "aggregates must not be null");
        recentBad = List.copyOf(recentBad);
        aggregates = List.copyOf(aggregates);
    }
}
