package com.hydroyura.eta.exercise.infrastructure.persistence;

/**
 * Дискриминатор вида темы упражнения в персистентном слое: предустановленная тема каталога
 * (значение в {@code topic} — slug), «своя тема» (значение — канонический текст) или тема
 * режима «Повторение» (значение — маркер {@code review}, при чтении игнорируется; issue #102).
 */
public enum TopicKind {
    CATALOG,
    CUSTOM,
    REVIEW
}
