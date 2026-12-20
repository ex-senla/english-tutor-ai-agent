package com.hydroyura.eta.dictionary.api.word;

import java.util.List;

public record WordProjection(
        WordInfoId id,
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech,
        WordStatus status
) {
}
