package com.hydroyura.eta.exercise.domain.topic;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Раздел или подраздел каталога: только навигация, не тема. Не имеет tier, CEFR и признаков
 * публикации — его видимость вычисляется по листьям-потомкам.
 */
@ValueObject
public record GrammarSection(
        String slug,
        String parentSlug,
        String name,
        String nameRu,
        int sortOrder
) implements GrammarNode {

    public GrammarSection {
        GrammarNode.requireValidSlug(slug, "slug");
        if (parentSlug != null) {
            GrammarNode.requireValidSlug(parentSlug, "parentSlug");
        }
        GrammarNode.requireName(name);
    }
}
