package com.hydroyura.eta.student.api.student;

import com.hydroyura.eta.student.api.lesson.LessonId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Строка истории завершённых уроков периода: дата начала, длительность в минутах (≥ 0), число
 * существующих слов урока (битые ссылки не учитываются) и сами слова в порядке добавления
 * (для PDF-отчёта; читаются тем же запросом словаря, без N+1 — согласовано на G4/D4).
 */
public record ProgressLessonSummary(
        LessonId lessonId,
        Instant startedAt,
        Instant endedAt,
        long durationMinutes,
        int wordCount,
        List<ProgressWord> words
) {

    public ProgressLessonSummary {
        Objects.requireNonNull(lessonId, "lessonId must not be null");
        Objects.requireNonNull(startedAt, "startedAt must not be null");
        words = List.copyOf(Objects.requireNonNull(words, "words must not be null"));
    }
}
