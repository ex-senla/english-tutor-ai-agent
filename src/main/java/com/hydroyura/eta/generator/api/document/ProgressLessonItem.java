package com.hydroyura.eta.generator.api.document;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Нейтральный урок для PDF-отчёта о прогрессе: дата начала, длительность в минутах и слова урока.
 */
public record ProgressLessonItem(
        Instant startedAt,
        long durationMinutes,
        List<ProgressWordItem> words
) {

    public ProgressLessonItem {
        Objects.requireNonNull(startedAt, "startedAt must not be null");
        words = List.copyOf(Objects.requireNonNull(words, "words must not be null"));
    }
}
