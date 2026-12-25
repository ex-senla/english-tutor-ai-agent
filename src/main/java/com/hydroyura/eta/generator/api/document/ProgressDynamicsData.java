package com.hydroyura.eta.generator.api.document;

/**
 * Нейтральная сводка динамики словаря для PDF-отчёта о прогрессе (без типов модуля student).
 */
public record ProgressDynamicsData(
        long totalWords,
        long addedInPeriod,
        long learnedInPeriod,
        long currentTotal,
        long currentNew,
        long currentInProgress,
        long currentLearned,
        long atStartTotal,
        long atStartNew,
        long atStartInProgress,
        long atStartLearned
) {
}
