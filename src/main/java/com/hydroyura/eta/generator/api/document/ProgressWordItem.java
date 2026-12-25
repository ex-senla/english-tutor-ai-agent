package com.hydroyura.eta.generator.api.document;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.List;
import java.util.Objects;

/**
 * Нейтральное слово для PDF-отчёта о прогрессе: значение, переводы в порядке сохранения, часть речи.
 */
public record ProgressWordItem(
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech
) {

    public ProgressWordItem {
        value = value == null ? "" : value;
        translations = List.copyOf(Objects.requireNonNull(translations, "translations must not be null"));
        Objects.requireNonNull(partOfSpeech, "partOfSpeech must not be null");
    }
}
