package com.hydroyura.eta.exercise.application.validation;

import java.util.Objects;

/**
 * Одно нарушение валидации: код, номер пункта (0-based, {@code null} для нарушений набора) и
 * детерминированное англоязычное сообщение, которое попадает в повторный запрос к LLM.
 */
public record Violation(ViolationCode code, Integer itemIndex, String message) {

    public Violation {
        Objects.requireNonNull(code, "code must not be null");
        Objects.requireNonNull(message, "message must not be null");
        if (itemIndex != null && itemIndex < 0) {
            throw new IllegalArgumentException("itemIndex must be non-negative or null");
        }
    }

    /** Нарушение конкретного пункта (нумерация с 1 в сообщении). */
    public static Violation of(ViolationCode code, int itemIndex, String message) {
        return new Violation(code, itemIndex, message);
    }

    /** Нарушение набора пунктов (без конкретного пункта). */
    public static Violation set(ViolationCode code, String message) {
        return new Violation(code, null, message);
    }
}
