package com.hydroyura.eta.student.api.student;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.List;
import java.util.Objects;

/**
 * Слово в отчёте о прогрессе: значение, переводы в порядке сохранения и часть речи из текущего
 * состояния словаря ученика.
 */
public record ProgressWord(
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech
) {

    public ProgressWord {
        Objects.requireNonNull(value, "value must not be null");
        Objects.requireNonNull(translations, "translations must not be null");
        translations = List.copyOf(translations);
        Objects.requireNonNull(partOfSpeech, "partOfSpeech must not be null");
    }
}
