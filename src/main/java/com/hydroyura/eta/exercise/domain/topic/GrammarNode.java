package com.hydroyura.eta.exercise.domain.topic;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Узел иерархического каталога грамматики: раздел ({@link GrammarSection}, только навигация) или
 * тема-лист ({@link GrammarTopic}, единственное, что можно выбрать для генерации).
 */
public sealed interface GrammarNode permits GrammarSection, GrammarTopic {

    /** Допустимый вид идентификатора: строчные латинские буквы, цифры, дефисы; 1…40 символов. */
    Pattern SLUG_PATTERN = Pattern.compile("[a-z0-9-]{1,40}");

    /** Стабильный уникальный идентификатор узла. */
    String slug();

    /** Родитель ({@code null} у корня). */
    String parentSlug();

    /** Английское название. */
    String name();

    /** Русское название (опционально, только для UI). */
    String nameRu();

    /** Порядок среди соседних узлов. */
    int sortOrder();

    static void requireValidSlug(String slug, String what) {
        Objects.requireNonNull(slug, what + " must not be null");
        if (!SLUG_PATTERN.matcher(slug).matches()) {
            throw new IllegalArgumentException(
                    "%s '%s' must match [a-z0-9-]{1,40}".formatted(what, slug));
        }
    }

    static void requireName(String name) {
        Objects.requireNonNull(name, "name must not be null");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
    }
}
