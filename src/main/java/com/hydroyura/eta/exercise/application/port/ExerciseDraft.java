package com.hydroyura.eta.exercise.application.port;

import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import java.util.List;
import java.util.Objects;

/**
 * Черновик сгенерированного AI-контента без идентичности.
 *
 * <p>Содержит только результат генерации LLM: текст упражнения, ожидаемые ответы и
 * структурированные пункты. Идентификатор, статус, тип, тема и тематическая тема
 * назначаются use case-ом генерации вне AI-вызова.</p>
 */
public record ExerciseDraft(
        String content,
        List<String> expectedAnswers,
        List<ExerciseItem> items
) {

    public ExerciseDraft {
        Objects.requireNonNull(content, "content must not be null");
        Objects.requireNonNull(expectedAnswers, "expectedAnswers must not be null");
        Objects.requireNonNull(items, "items must not be null");
        expectedAnswers = List.copyOf(expectedAnswers);
        items = List.copyOf(items);
    }
}
