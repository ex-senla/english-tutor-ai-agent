package com.hydroyura.eta.student.api.student;

import com.hydroyura.eta.student.api.lesson.LessonId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Детализация одного завершённого урока ученика: дата начала, длительность и слова в порядке
 * добавления в урок ({@code lesson_word_info.position}); битые ссылки пропущены.
 */
public record LessonProgressDetails(
        LessonId lessonId,
        Instant startedAt,
        Instant endedAt,
        long durationMinutes,
        List<ProgressWord> words
) {

    public LessonProgressDetails {
        Objects.requireNonNull(lessonId, "lessonId must not be null");
        Objects.requireNonNull(startedAt, "startedAt must not be null");
        words = List.copyOf(Objects.requireNonNull(words, "words must not be null"));
    }
}
