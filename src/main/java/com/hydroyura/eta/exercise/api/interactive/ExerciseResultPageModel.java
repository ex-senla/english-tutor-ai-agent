package com.hydroyura.eta.exercise.api.interactive;

import java.util.List;
import java.util.Objects;

/**
 * Модель страницы результата проверки.
 *
 * <p>Содержит только по-пунктовые вердикты, процент, метаданные попыток и служебный признак
 * повторной попытки — без ожидаемых ответов и текстового фидбека «ожидалось: …».</p>
 */
public record ExerciseResultPageModel(
        String token,
        List<Boolean> itemResults,
        int scorePercent,
        boolean passed,
        boolean canRetry,
        int attemptsUsed,
        int attemptsTotal
) {

    public ExerciseResultPageModel {
        Objects.requireNonNull(token, "token must not be null");
        itemResults = itemResults == null ? List.of() : List.copyOf(itemResults);
    }
}
