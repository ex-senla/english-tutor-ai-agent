package com.hydroyura.eta.dictionary.api.word;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Проекция слова к повторению (issue #102, design D4): значение, переводы в сохранённом порядке,
 * часть речи, статус и дата следующего повторения.
 */
public record ReviewWordProjection(
        WordInfoId id,
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech,
        WordStatus status,
        LocalDate nextReviewAt
) {

    public ReviewWordProjection {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(value, "value must not be null");
        Objects.requireNonNull(translations, "translations must not be null");
        translations = List.copyOf(translations);
        Objects.requireNonNull(partOfSpeech, "partOfSpeech must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(nextReviewAt, "nextReviewAt must not be null");
    }
}
