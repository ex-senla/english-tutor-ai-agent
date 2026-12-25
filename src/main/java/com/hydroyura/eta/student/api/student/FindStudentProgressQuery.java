package com.hydroyura.eta.student.api.student;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Запрос отчёта о прогрессе ученика за период. Границы включительны
 * ({@code from ≤ момент ≤ to}); пустая нижняя граница означает «Всё время».
 */
public record FindStudentProgressQuery(
        StudentId studentId,
        Optional<Instant> from,
        Instant to
) {

    public FindStudentProgressQuery {
        Objects.requireNonNull(studentId, "studentId must not be null");
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
    }
}
