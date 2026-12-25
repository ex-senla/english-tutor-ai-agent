package com.hydroyura.eta.generator.api.document;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Команда генерации PDF-отчёта о прогрессе ученика за период. Нейтральные поля без зависимостей
 * от модулей {@code student}/{@code chatbot}: подписи и диапазон периода приходят готовыми строками.
 */
public record GenerateProgressPdfCommand(
        String studentName,
        String cefrLevel,
        String periodToken,
        String periodLabel,
        String periodRange,
        Instant generatedAt,
        ProgressDynamicsData dynamics,
        List<ProgressWordItem> learnedWords,
        List<ProgressLessonItem> lessons
) {

    public GenerateProgressPdfCommand {
        studentName = studentName == null ? "" : studentName;
        cefrLevel = cefrLevel == null ? "" : cefrLevel;
        periodToken = periodToken == null ? "" : periodToken;
        periodLabel = periodLabel == null ? "" : periodLabel;
        periodRange = periodRange == null ? "" : periodRange;
        Objects.requireNonNull(generatedAt, "generatedAt must not be null");
        Objects.requireNonNull(dynamics, "dynamics must not be null");
        learnedWords = List.copyOf(Objects.requireNonNull(learnedWords, "learnedWords must not be null"));
        lessons = List.copyOf(Objects.requireNonNull(lessons, "lessons must not be null"));
    }
}
