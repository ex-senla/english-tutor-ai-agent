package com.hydroyura.eta.dictionary.api.dictionary;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.List;

public record AddWordCommand(
        DictionaryId dictionaryId,
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech
) {
}
