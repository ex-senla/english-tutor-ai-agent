package com.hydroyura.eta.exercise.application.prompt;

import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.util.Objects;
import java.util.Optional;

/**
 * Грамматическая цель запроса: тема каталога со спецификацией (слой 3 промпта) или «своя тема» —
 * только название, без спецификации.
 *
 * @param name          английское название темы (для «своей» — введённый текст)
 * @param grammarTopic  тема каталога; {@code null} для «своей темы»
 * @param specification спецификация темы каталога; {@code null} для «своей темы»
 */
public record PromptTopic(String name, GrammarTopic grammarTopic, TopicSpecification specification) {

    public PromptTopic {
        Objects.requireNonNull(name, "name must not be null");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if ((grammarTopic == null) != (specification == null)) {
            throw new IllegalArgumentException("grammarTopic and specification must be given together");
        }
    }

    public static PromptTopic catalog(GrammarTopic topic, TopicSpecification specification) {
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(specification, "specification must not be null");
        return new PromptTopic(topic.name(), topic, specification);
    }

    public static PromptTopic custom(String name) {
        return new PromptTopic(name, null, null);
    }

    public Optional<TopicSpecification> spec() {
        return Optional.ofNullable(specification);
    }

    /**
     * Область применения темы для уровня ученика (D19): уровень ученика зажимается в диапазон уровней темы,
     * затем берётся запись {@code levelScope} этого уровня (или ближайшего меньшего). Пусто для «своей темы» и
     * для темы без {@code levelScope}.
     */
    public Optional<LevelScope> scopeFor(CefrLevel studentLevel) {
        if (grammarTopic == null) {
            return Optional.empty();
        }
        var level = grammarTopic.clamp(studentLevel);
        return specification.scopeFor(level).map(text -> new LevelScope(level, text));
    }

    /** Область применения темы на конкретном (зажатом) уровне. */
    public record LevelScope(CefrLevel level, String text) {
    }
}
