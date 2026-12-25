package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordValidationException;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import java.util.List;

@RequiredArgsConstructor
public final class WordInfoFactory {

    private final WordInfoSpecifications specifications;

    private final int defaultTargetRepetitions;

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech
    ) {
        return create(word, translations, partOfSpeech, defaultTargetRepetitions);
    }

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            Instant createdAt
    ) {
        return create(word, translations, partOfSpeech, defaultTargetRepetitions, createdAt);
    }

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            int targetRepetitions
    ) {
        return create(word, translations, partOfSpeech, targetRepetitions, Instant.now());
    }

    public WordInfo create(
            Word word,
            List<String> translations,
            PartOfSpeech partOfSpeech,
            int targetRepetitions,
            Instant createdAt
    ) {
        var wordInfo = new WordInfo(
                WordInfoId.generate(),
                word,
                translations,
                partOfSpeech,
                targetRepetitions,
                0,
                0,
                createdAt
        );

        if (!specifications.validForCreation().isSatisfiedBy(wordInfo)) {
            throw new WordValidationException(word.value());
        }

        return wordInfo;
    }
}
