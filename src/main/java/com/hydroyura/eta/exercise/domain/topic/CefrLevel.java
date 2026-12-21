package com.hydroyura.eta.exercise.domain.topic;

import java.util.Locale;
import java.util.Objects;

/**
 * Уровень CEFR. Порядок констант = порядок сложности.
 */
public enum CefrLevel {

    A1, A2, B1, B2, C1, C2;

    /**
     * Разбирает уровень без учёта регистра и окружающих пробелов.
     *
     * @throws IllegalArgumentException если значение пустое или не входит в A1…C2
     */
    public static CefrLevel parse(String value) {
        Objects.requireNonNull(value, "CEFR level must not be null");
        var normalized = value.trim().toUpperCase(Locale.ROOT);
        for (var level : values()) {
            if (level.name().equals(normalized)) {
                return level;
            }
        }
        throw new IllegalArgumentException("Unknown CEFR level: '%s' (expected A1…C2)".formatted(value));
    }

    /**
     * Зажимает уровень в диапазон {@code [min, max]}: ниже {@code min} → {@code min}, выше
     * {@code max} → {@code max}.
     */
    public CefrLevel clamp(CefrLevel min, CefrLevel max) {
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        if (min.compareTo(max) > 0) {
            throw new IllegalArgumentException("min %s is above max %s".formatted(min, max));
        }
        if (compareTo(min) < 0) {
            return min;
        }
        return compareTo(max) > 0 ? max : this;
    }
}
