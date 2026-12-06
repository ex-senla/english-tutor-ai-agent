package com.hydroyura.eta.exercise.api.interactive;

import java.util.List;
import java.util.Objects;

/**
 * Студенческая view-модель пункта решения: предложение, варианты и индекс.
 *
 * <p>Намеренно не содержит {@code correctAnswer}/ожидаемый ответ — ожидаемые ответы не
 * отдаются ученику ни в разметке страницы, ни в данных до/после проверки.</p>
 */
public record ExerciseItemViewModel(
        int index,
        String sentence,
        List<String> options
) {

    public ExerciseItemViewModel {
        Objects.requireNonNull(sentence, "sentence must not be null");
        options = options == null ? List.of() : List.copyOf(options);
    }
}
