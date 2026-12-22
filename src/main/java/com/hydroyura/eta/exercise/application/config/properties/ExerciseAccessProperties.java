package com.hydroyura.eta.exercise.application.config.properties;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import java.util.Objects;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки модели доступа к темам. {@code custom-topic-tier} — tier «своей темы» (по умолчанию
 * {@code PREMIUM}: единственный надёжный способ не обойти paywall вводом названия платной темы).
 * Значение вне {@link AccessTier} приводит к ошибке биндинга на старте.
 */
@Getter
@ConfigurationProperties(prefix = "eta.exercise.access")
public class ExerciseAccessProperties {

    private AccessTier customTopicTier = AccessTier.PREMIUM;

    public void setCustomTopicTier(AccessTier customTopicTier) {
        this.customTopicTier = Objects.requireNonNull(customTopicTier, "customTopicTier must not be null");
    }
}
