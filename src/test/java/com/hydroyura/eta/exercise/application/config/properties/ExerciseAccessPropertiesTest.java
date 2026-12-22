package com.hydroyura.eta.exercise.application.config.properties;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExerciseAccessPropertiesTest {

    private static ExerciseAccessProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bind("eta.exercise.access", Bindable.of(ExerciseAccessProperties.class))
                .orElseGet(ExerciseAccessProperties::new);
    }

    @Test
    void customTopicTierShouldDefaultToPremium() {
        assertThat(new ExerciseAccessProperties().getCustomTopicTier()).isEqualTo(AccessTier.PREMIUM);
        assertThat(bind(Map.of()).getCustomTopicTier()).isEqualTo(AccessTier.PREMIUM);
    }

    @Test
    void shouldAcceptFreeWithRelaxedBinding() {
        assertThat(bind(Map.of("eta.exercise.access.custom-topic-tier", "FREE")).getCustomTopicTier())
                .isEqualTo(AccessTier.FREE);
        assertThat(bind(Map.of("eta.exercise.access.customTopicTier", "premium")).getCustomTopicTier())
                .isEqualTo(AccessTier.PREMIUM);
    }

    @Test
    void shouldRejectGarbageValue() {
        assertThatThrownBy(() -> bind(Map.of("eta.exercise.access.custom-topic-tier", "GOLD")))
                .isInstanceOf(BindException.class);
    }

    @Test
    void blankValueShouldFallBackToSecurePremiumDefault() {
        assertThat(bind(Map.of("eta.exercise.access.custom-topic-tier", "")).getCustomTopicTier())
                .isEqualTo(AccessTier.PREMIUM);
    }
}
