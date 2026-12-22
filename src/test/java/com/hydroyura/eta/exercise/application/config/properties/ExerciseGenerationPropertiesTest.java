package com.hydroyura.eta.exercise.application.config.properties;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class ExerciseGenerationPropertiesTest {

    @Test
    void shouldDefaultToFiveSentencesAndSentenceWordLimitsPerLevel() {
        var properties = new ExerciseGenerationProperties();

        assertThat(properties.getSentenceCount()).isEqualTo(5);
        assertThat(properties.maxSentenceWords(CefrLevel.A1)).isEqualTo(10);
        assertThat(properties.maxSentenceWords(CefrLevel.A2)).isEqualTo(14);
        assertThat(properties.maxSentenceWords(CefrLevel.B1)).isEqualTo(18);
        assertThat(properties.maxSentenceWords(CefrLevel.B2)).isEqualTo(24);
        assertThat(properties.maxSentenceWords(CefrLevel.C1)).isEqualTo(30);
        assertThat(properties.maxSentenceWords(CefrLevel.C2)).isEqualTo(36);
    }

    @Test
    void shouldOverrideSingleLevelLimitAndKeepOthersWhenBound() {
        var source = new MapConfigurationPropertySource(Map.of(
                "eta.exercise.generation.max-sentence-words.a1", "8"));

        var properties = new Binder(source).bind("eta.exercise.generation", ExerciseGenerationProperties.class).get();

        assertThat(properties.maxSentenceWords(CefrLevel.A1)).isEqualTo(8);
        assertThat(properties.maxSentenceWords(CefrLevel.A2)).isEqualTo(14);
    }
}
