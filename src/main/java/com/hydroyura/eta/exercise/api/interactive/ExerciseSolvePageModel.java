package com.hydroyura.eta.exercise.api.interactive;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;
import java.util.Objects;

/**
 * Модель страницы решения интерактивного упражнения.
 *
 * <p>Не содержит ожидаемых ответов: только токен (для формы), тип/тема/тематика, пункты,
 * оставшиеся попытки и лимит времени.</p>
 */
public record ExerciseSolvePageModel(
        String token,
        ExerciseType exerciseType,
        String topicLabel,
        String thematicTopic,
        List<ExerciseItemViewModel> items,
        int attemptsRemaining,
        long timeLimitMinutes
) {

    public ExerciseSolvePageModel {
        Objects.requireNonNull(token, "token must not be null");
        Objects.requireNonNull(exerciseType, "exerciseType must not be null");
        Objects.requireNonNull(topicLabel, "topicLabel must not be null");
        items = items == null ? List.of() : List.copyOf(items);
    }
}
