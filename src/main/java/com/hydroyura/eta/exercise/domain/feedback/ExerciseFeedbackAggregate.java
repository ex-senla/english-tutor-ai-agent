package com.hydroyura.eta.exercise.domain.feedback;

import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.Objects;

/**
 * Агрегат оценок по теме и типу упражнения (число 👍 и 👎).
 */
public record ExerciseFeedbackAggregate(ExerciseTopic topic, ExerciseType type, long good, long bad) {

    public ExerciseFeedbackAggregate {
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(type, "type must not be null");
    }
}
