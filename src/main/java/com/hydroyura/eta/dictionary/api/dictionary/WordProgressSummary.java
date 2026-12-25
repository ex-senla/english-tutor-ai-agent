package com.hydroyura.eta.dictionary.api.dictionary;

import java.util.List;
import java.util.Objects;

/**
 * Сводка прогресса словаря за период: добавленные и выученные за период слова, текущий срез
 * словаря и срез «было на начало периода» (для «Всё время» — нулевой).
 */
public record WordProgressSummary(
        long addedInPeriod,
        List<WordProgressItem> learnedWords,
        DictionaryStats current,
        DictionaryStats atStart
) {

    public WordProgressSummary {
        learnedWords = List.copyOf(Objects.requireNonNull(learnedWords, "learnedWords must not be null"));
        Objects.requireNonNull(current, "current must not be null");
        Objects.requireNonNull(atStart, "atStart must not be null");
    }
}
