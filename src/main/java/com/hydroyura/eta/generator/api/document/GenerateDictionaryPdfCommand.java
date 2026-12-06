package com.hydroyura.eta.generator.api.document;

import com.hydroyura.eta.dictionary.api.word.WordProjection;
import java.util.List;
import java.util.Objects;

public record GenerateDictionaryPdfCommand(
        String studentName,
        String cefrLevel,
        List<WordProjection> words
) {

    public GenerateDictionaryPdfCommand {
        Objects.requireNonNull(words, "words must not be null");
        words = List.copyOf(words);
        studentName = studentName == null ? "" : studentName;
        cefrLevel = cefrLevel == null ? "" : cefrLevel;
    }
}
