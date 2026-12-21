package com.hydroyura.eta.exercise.domain.topic;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Тема-лист каталога: одна грамматическая конструкция = одна учебная цель.
 *
 * <p>{@code published}, {@code enabled} и {@code accessTier} — независимые признаки: тема
 * <em>видима</em> и доступна для выбора и генерации только при {@code published ∧ enabled}.
 * Методическая спецификация живёт отдельно ({@link TopicSpecification}).</p>
 *
 * @param slug       стабильный уникальный идентификатор
 * @param parentSlug родитель (подраздел или корень)
 * @param name       английское название
 * @param nameRu     русское название (опционально)
 * @param sortOrder  порядок среди соседних узлов
 * @param cefrLevels непустой набор уровней CEFR (по возрастанию, без повторов)
 * @param accessTier уровень доступа
 * @param published  тема показывается пользователям
 * @param enabled    тема поддерживается генератором (есть полная спецификация)
 */
@ValueObject
public record GrammarTopic(
        String slug,
        String parentSlug,
        String name,
        String nameRu,
        int sortOrder,
        List<CefrLevel> cefrLevels,
        AccessTier accessTier,
        boolean published,
        boolean enabled
) implements GrammarNode {

    public GrammarTopic {
        GrammarNode.requireValidSlug(slug, "slug");
        if (parentSlug != null) {
            GrammarNode.requireValidSlug(parentSlug, "parentSlug");
        }
        GrammarNode.requireName(name);
        Objects.requireNonNull(cefrLevels, "cefrLevels must not be null");
        if (cefrLevels.isEmpty()) {
            throw new IllegalArgumentException("cefrLevels must not be empty");
        }
        cefrLevels = List.copyOf(new TreeSet<>(cefrLevels));
        Objects.requireNonNull(accessTier, "accessTier must not be null");
    }

    /** Тема видима и доступна для выбора/генерации: {@code published ∧ enabled}. */
    public boolean visible() {
        return published && enabled;
    }

    public CefrLevel minLevel() {
        return cefrLevels.getFirst();
    }

    public CefrLevel maxLevel() {
        return cefrLevels.getLast();
    }

    /**
     * Зажимает уровень ученика в диапазон уровней темы (D19): вне диапазона генерация не
     * блокируется, а область применения берётся для ближайшего уровня темы.
     */
    public CefrLevel clamp(CefrLevel studentLevel) {
        Objects.requireNonNull(studentLevel, "studentLevel must not be null");
        return studentLevel.clamp(minLevel(), maxLevel());
    }
}
