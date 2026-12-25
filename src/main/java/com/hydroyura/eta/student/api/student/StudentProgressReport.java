package com.hydroyura.eta.student.api.student;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-модель отчёта о прогрессе ученика за период: имя, уровень, границы периода, динамика
 * словаря, выученные за период слова и история завершённых уроков.
 */
public record StudentProgressReport(
        String studentName,
        CefrLevel level,
        Optional<Instant> from,
        Instant to,
        ProgressDynamics dynamics,
        List<ProgressWord> learnedWords,
        List<ProgressLessonSummary> lessons
) {

    public StudentProgressReport {
        Objects.requireNonNull(studentName, "studentName must not be null");
        Objects.requireNonNull(level, "level must not be null");
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        Objects.requireNonNull(dynamics, "dynamics must not be null");
        learnedWords = List.copyOf(Objects.requireNonNull(learnedWords, "learnedWords must not be null"));
        lessons = List.copyOf(Objects.requireNonNull(lessons, "lessons must not be null"));
    }
}
