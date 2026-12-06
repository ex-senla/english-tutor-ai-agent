package com.hydroyura.eta.exercise.infrastructure.persistence;

/**
 * Дискриминатор вида темы упражнения в персистентном слое: предустановленная тема каталога
 * (значение в {@code topic} — slug) или «своя тема» (значение — канонический текст).
 */
public enum TopicKind {
    CATALOG,
    CUSTOM
}
