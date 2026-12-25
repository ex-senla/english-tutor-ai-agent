package com.hydroyura.eta.exercise.infrastructure.persistence;

/**
 * Дискриминатор вида темы упражнения в персистентном слое: предустановленная тема каталога
 * (значение в {@code topic} — slug), «своя тема» (значение — канонический текст) или тема
 * режима «Повторение» (значение — маркер {@code review}, при чтении игнорируется; issue #102) или
 * «без темы» детерминированного типа (значение — пустая строка; issue #103, design D4).
 */
public enum TopicKind {
    CATALOG,
    CUSTOM,
    REVIEW,
    NONE
}
