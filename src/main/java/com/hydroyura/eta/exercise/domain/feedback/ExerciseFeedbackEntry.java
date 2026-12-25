package com.hydroyura.eta.exercise.domain.feedback;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import java.time.Instant;
import java.util.Objects;

/**
 * Проекция последних оценок заданного рейтинга с общим числом оценок этого рейтинга в БД.
 *
 * @param totalForRating общее число оценок с этим рейтингом (из {@code COUNT(*) OVER ()}, не
 *                       ограниченное лимитом выборки)
 */
public record ExerciseFeedbackEntry(ExerciseId exerciseId, FeedbackRating rating, Instant ratedAt,
        ExerciseType type, ExerciseTopic topic, long totalForRating) {

    public ExerciseFeedbackEntry {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(rating, "rating must not be null");
        Objects.requireNonNull(ratedAt, "ratedAt must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(topic, "topic must not be null");
    }
}
