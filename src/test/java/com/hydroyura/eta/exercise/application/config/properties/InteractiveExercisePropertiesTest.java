package com.hydroyura.eta.exercise.application.config.properties;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class InteractiveExercisePropertiesTest {

    @Test
    void shouldHaveDefaults() {
        var properties = new InteractiveExerciseProperties();

        assertThat(properties.getAttempts()).isEqualTo(2);
        assertThat(properties.getPassThresholdPercent()).isEqualTo(60);
        assertThat(properties.getTimeLimit()).isEqualTo(Duration.ofMinutes(30));
        assertThat(properties.getTtl()).isEqualTo(Duration.ofDays(7));
        assertThat(properties.getBaseUrl()).isEqualTo("http://localhost:8080");
    }

    @Test
    void shouldBindWithRelaxedBinding() {
        var source = new MapConfigurationPropertySource(Map.of(
                "eta.exercise.interactive.attempts", "3",
                "eta.exercise.interactive.pass-threshold-percent", "75",
                "eta.exercise.interactive.time-limit", "PT45M",
                "eta.exercise.interactive.ttl", "P14D",
                "eta.exercise.interactive.base-url", "https://eta.example.com"));

        var properties = new Binder(source)
                .bind("eta.exercise.interactive", Bindable.of(InteractiveExerciseProperties.class))
                .get();

        assertThat(properties.getAttempts()).isEqualTo(3);
        assertThat(properties.getPassThresholdPercent()).isEqualTo(75);
        assertThat(properties.getTimeLimit()).isEqualTo(Duration.ofMinutes(45));
        assertThat(properties.getTtl()).isEqualTo(Duration.ofDays(14));
        assertThat(properties.getBaseUrl()).isEqualTo("https://eta.example.com");
    }
}
