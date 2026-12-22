package com.hydroyura.eta.exercise.api.exercise;

import com.hydroyura.eta.shared.api.DomainException;
import java.util.Objects;

/**
 * Тема недоступна преподавателю по его тарифному плану (план не даёт нужный {@link AccessTier}).
 *
 * <p>Намеренно <em>не</em> наследует {@link ExerciseGenerationException}: это бизнес-отказ в доступе,
 * а не сбой генерации. От {@link TopicUnavailableException} (тема скрыта/неизвестна для любого плана)
 * отличается тем, что тема существует и открывается платным планом (design D10, D23).</p>
 */
public class TopicAccessDeniedException extends DomainException {

    private final String topicLabel;

    private final AccessTier requiredTier;

    /**
     * @param topicLabel   метка темы для журнала: slug каталога или {@code custom-topic} (без пользовательского текста)
     * @param requiredTier tier, которого не хватило плану
     */
    public TopicAccessDeniedException(String topicLabel, AccessTier requiredTier) {
        super("Topic requires %s access: %s".formatted(
                Objects.requireNonNull(requiredTier, "requiredTier must not be null"), topicLabel));
        this.topicLabel = topicLabel;
        this.requiredTier = requiredTier;
    }

    public String topicLabel() {
        return topicLabel;
    }

    public AccessTier requiredTier() {
        return requiredTier;
    }
}
