package com.hydroyura.eta.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.GapFillContract;
import com.hydroyura.eta.exercise.application.type.MultipleChoiceContract;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Фабрика ответов «LLM» должна выдавать то, что проходит полный валидатор: на этом держатся E2E-stub'ы. */
class ExerciseLlmFixturesTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final ExerciseValidator VALIDATOR = validator();

    private static ExerciseValidator validator() {
        var properties = new ExerciseGenerationProperties();
        var contracts = new ExerciseTypeContracts(List.of(new GapFillContract(), new MultipleChoiceContract()));
        return new ExerciseValidator(contracts, properties);
    }

    private static TopicSpecification presentSimple() {
        return CATALOG.topicSpec("present-simple").orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(ints = {1,
            5,
            10,
            12})
    void gapFillJsonShouldPassValidatorWithRequestedCountAndDistinctSentences(int count) {
        var items = new GapFillContract().parse(ExerciseLlmFixtures.gapFillJson(count));

        assertThat(items).hasSize(count);
        assertThat(VALIDATOR.validate(ExerciseType.FILL_IN_THE_BLANK, items, presentSimple(), CefrLevel.A1, count)
                .ok()).isTrue();
        assertThat(new HashSet<>(items.stream().map(CandidateItem::sentence).toList())).hasSize(count);
    }

    @ParameterizedTest
    @ValueSource(ints = {1,
            5,
            10,
            12})
    void multipleChoiceJsonShouldPassValidatorWithRequestedCountAndDistinctSentences(int count) {
        var items = new MultipleChoiceContract().parse(ExerciseLlmFixtures.multipleChoiceJson(count));

        assertThat(items).hasSize(count);
        assertThat(VALIDATOR.validate(ExerciseType.MULTIPLE_CHOICE, items, presentSimple(), CefrLevel.A1, count)
                .ok()).isTrue();
        assertThat(new HashSet<>(items.stream().map(CandidateItem::sentence).toList())).hasSize(count);
    }

    @Test
    void shouldPutRequestedFirstItemFirstAndKeepTheRestDistinct() {
        var items = new GapFillContract().parse(
                ExerciseLlmFixtures.gapFillJson("I ___ (eat) an apple.", "eat", ExerciseLlmFixtures.DEFAULT_COUNT));

        assertThat(items).hasSize(ExerciseLlmFixtures.DEFAULT_COUNT);
        assertThat(items.getFirst().sentence()).isEqualTo("I ___ (eat) an apple.");
        assertThat(items.getFirst().answer()).isEqualTo("eat");
        assertThat(new HashSet<>(items.stream().map(CandidateItem::answer).toList())).hasSize(items.size());
    }

    @Test
    void completionShouldDispatchByType() {
        assertThat(ExerciseLlmFixtures.completion(ExerciseType.FILL_IN_THE_BLANK, 2).text())
                .doesNotContain("options");
        assertThat(ExerciseLlmFixtures.completion(ExerciseType.MULTIPLE_CHOICE, 2).text()).contains("options");
    }
}
