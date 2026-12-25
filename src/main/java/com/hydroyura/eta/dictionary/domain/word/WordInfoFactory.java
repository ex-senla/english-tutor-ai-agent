package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordValidationException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class WordInfoFactory {

    private final WordInfoSpecifications specifications;

    private final int defaultTargetRepetitions;

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            LocalDate today
    ) {
        return create(word, translations, partOfSpeech, defaultTargetRepetitions, today);
    }

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            LocalDate today,
            Instant createdAt
    ) {
        return create(word, translations, partOfSpeech, defaultTargetRepetitions, today, createdAt);
    }

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            int targetRepetitions,
            LocalDate today
    ) {
        return create(word, translations, partOfSpeech, targetRepetitions, today, Instant.now());
    }

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            int targetRepetitions,
            LocalDate today,
            Instant createdAt
    ) {
        Objects.requireNonNull(today, "today must not be null");
        var wordInfo = new WordInfo(
                WordInfoId.generate(),
                word,
                translations,
                partOfSpeech,
                targetRepetitions,
                0,
                0,
                today,
                createdAt
        );

        if (!specifications.validForCreation().isSatisfiedBy(wordInfo)) {
            throw new WordValidationException(word.value());
        }

        return wordInfo;
    }
}
