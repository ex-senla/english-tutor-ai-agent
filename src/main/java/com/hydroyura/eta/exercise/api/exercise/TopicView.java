package com.hydroyura.eta.exercise.api.exercise;

import java.util.List;
import java.util.Objects;

/**
 * Read-проекция узла каталога для чат-бота.
 *
 * @param slug       стабильный идентификатор узла
 * @param name       английское название
 * @param nameRu     русское название (опционально)
 * @param leaf       {@code true} для листа (тема), {@code false} для раздела (только навигация)
 * @param accessTier уровень доступа листа; {@code null} у раздела
 * @param cefrLevels уровни CEFR листа по возрастанию ({@code "A1"}…{@code "C2"}); пусто у раздела
 */
public record TopicView(String slug, String name, String nameRu, boolean leaf, AccessTier accessTier,
        List<String> cefrLevels) {

    public TopicView {
        Objects.requireNonNull(slug, "slug must not be null");
        Objects.requireNonNull(name, "name must not be null");
        cefrLevels = Objects.isNull(cefrLevels) ? List.of() : List.copyOf(cefrLevels);
    }
}
