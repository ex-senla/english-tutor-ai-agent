package com.hydroyura.eta.exercise.application.validation;

import java.util.List;
import java.util.Objects;

/**
 * Результат валидации набора пунктов: список всех нарушений (собираются сразу, не fail-first).
 *
 * @param violations нарушения; пусто — набор корректен
 */
public record ValidationReport(List<Violation> violations) {

    public ValidationReport {
        Objects.requireNonNull(violations, "violations must not be null");
        violations = List.copyOf(violations);
    }

    public boolean ok() {
        return violations.isEmpty();
    }

    /** Сообщения нарушений для блока «предыдущая попытка» повторного запроса (порядок детерминирован). */
    public List<String> messages() {
        return violations.stream().map(Violation::message).toList();
    }

    public static ValidationReport of(List<Violation> violations) {
        return new ValidationReport(violations);
    }
}
