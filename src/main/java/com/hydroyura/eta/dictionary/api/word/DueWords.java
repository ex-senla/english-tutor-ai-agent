package com.hydroyura.eta.dictionary.api.word;

import java.util.List;
import java.util.Objects;

/**
 * Слова словаря, срок повторения которых наступил (issue #102, design D4): упорядоченный список
 * и их количество.
 */
public record DueWords(List<ReviewWordProjection> words, int total) {

    public DueWords {
        Objects.requireNonNull(words, "words must not be null");
        words = List.copyOf(words);
        if (total < 0 || total != words.size()) {
            throw new IllegalArgumentException("total must equal words size, was " + total);
        }
    }
}
