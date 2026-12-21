package com.hydroyura.eta.exercise.application.topic;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Контракт курируемых промпт-фрагментов: фрагмент не переопределяет плейсхолдеры и JSON-формат
 * базового промпта и остаётся единым для обоих типов упражнения, а также содержит курируемый
 * методический материал (формы, паттерны, примеры, ошибки).
 *
 * <p>Тест остаётся на 5 курируемых фрагментах v1 (все входят в 12 опубликованных тем каталога v2;
 * из них FREE — только {@code present-simple} и {@code past-simple}). Фрагменты остальных 7
 * опубликованных PREMIUM-тем шаблонные и содержат «fill-in-the-blank»/«multiple» — контракт на них
 * не распространяется. Тест и все 12 фрагментов удаляются в PR-3 серии #166 (задача 3.7).</p>
 */
class FreeTopicPromptContractTest {

    private static final Set<String> CURATED_SLUGS = Set.of(
            "present-simple", "past-simple", "present-continuous", "present-perfect", "future-simple");

    private static final Map<String, Set<String>> FORM_MARKERS = Map.of(
            "present-simple", Set.of("-s/-es", "do/does"),
            "past-simple", Set.of("regular", "irregular", "did"),
            "present-continuous", Set.of("be + -ing", "-ing"),
            "present-perfect", Set.of("have/has", "participle"),
            "future-simple", Set.of("will", "be going to"));

    private static final Set<String> COMMON_MARKERS = Set.of(
            "Affirmative", "Negative", "Question", "Examples", "mistake");

    private static final Set<String> FORBIDDEN_PLACEHOLDERS = Set.of("{level}", "{count}", "{topicGuidance}");

    private static final Set<String> FORBIDDEN_JSON_MARKERS = Set.of(
            "\"items\"", "\"options\"", "\"correctAnswer\"", "Respond with ONLY a valid JSON");

    @Test
    void shouldKeepPromptContractForFreeTopicFragments() {
        for (var slug : CURATED_SLUGS) {
            var fragment = loadFragment(slug);
            assertThat(fragment).as("fragment for %s must not be blank", slug).isNotBlank();
            var lower = fragment.toLowerCase();

            for (var placeholder : FORBIDDEN_PLACEHOLDERS) {
                assertThat(lower)
                        .as("%s must not contain placeholder %s", slug, placeholder)
                        .doesNotContain(placeholder);
            }
            for (var marker : FORBIDDEN_JSON_MARKERS) {
                assertThat(lower)
                        .as("%s must not redefine JSON format with %s", slug, marker)
                        .doesNotContain(marker.toLowerCase());
            }
            assertThat(lower)
                    .as("%s must be a single block without per-exercise-type branching", slug)
                    .doesNotContain("fill-in-the-blank", "multiple");
        }
    }

    @Test
    void shouldContainCuratedMaterialInFreeTopicFragments() {
        for (var slug : CURATED_SLUGS) {
            var fragment = loadFragment(slug);
            assertThat(fragment).as("fragment for %s must not be blank", slug).isNotBlank();
            var lower = fragment.toLowerCase();

            for (var marker : COMMON_MARKERS) {
                assertThat(lower)
                        .as("%s must contain structural marker %s", slug, marker)
                        .contains(marker.toLowerCase());
            }
            for (var marker : FORM_MARKERS.get(slug)) {
                assertThat(lower)
                        .as("%s must contain topic form marker %s", slug, marker)
                        .contains(marker.toLowerCase());
            }
        }
    }

    private String loadFragment(String slug) {
        var path = "/exercise/topics/prompts/" + slug + ".txt";
        try (var in = FreeTopicPromptContractTest.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read prompt fragment: " + path, e);
        }
    }
}
