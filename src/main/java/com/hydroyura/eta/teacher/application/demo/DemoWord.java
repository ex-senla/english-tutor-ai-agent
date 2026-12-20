package com.hydroyura.eta.teacher.application.demo;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.List;

public record DemoWord(
        String value,
        List<String> translations,
        PartOfSpeech partOfSpeech
) {
}
