package com.hydroyura.eta.dictionary.api.dictionary;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Слово, выученное за период: текущие переводы (в порядке сохранения) и часть речи,
 * дата последнего попадающего в период события {@code LEARNED}.
 */
public record WordProgressItem(
        WordInfoId wordInfoId,
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech,
        Instant lastLearnedAt
) {

    public WordProgressItem {
        Objects.requireNonNull(wordInfoId, "wordInfoId must not be null");
        Objects.requireNonNull(value, "value must not be null");
        Objects.requireNonNull(translations, "translations must not be null");
        translations = List.copyOf(translations);
        Objects.requireNonNull(partOfSpeech, "partOfSpeech must not be null");
        Objects.requireNonNull(lastLearnedAt, "lastLearnedAt must not be null");
    }
}
