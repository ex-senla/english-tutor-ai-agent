package com.hydroyura.eta.student.api.student;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import java.util.Objects;

/**
 * Динамика словаря ученика за период: добавлено/выучено за период и срезы «сейчас» и
 * «было на начало периода» (для «Всё время» начальный срез нулевой).
 */
public record ProgressDynamics(
        long totalWords,
        long addedInPeriod,
        long learnedInPeriod,
        DictionaryStats current,
        DictionaryStats atStart
) {

    public ProgressDynamics {
        Objects.requireNonNull(current, "current must not be null");
        Objects.requireNonNull(atStart, "atStart must not be null");
    }
}
