package com.hydroyura.eta.student.api.lesson;

import com.hydroyura.eta.student.api.student.StudentId;
import java.time.Instant;
import java.util.Objects;

/**
 * Лёгкая проекция активного урока ученика для восстановления урока из чат-бота.
 */
public record ActiveLessonSummary(LessonId lessonId, StudentId studentId, Instant startedAt) {

    public ActiveLessonSummary {
        Objects.requireNonNull(lessonId, "lessonId must not be null");
        Objects.requireNonNull(studentId, "studentId must not be null");
        Objects.requireNonNull(startedAt, "startedAt must not be null");
    }
}
