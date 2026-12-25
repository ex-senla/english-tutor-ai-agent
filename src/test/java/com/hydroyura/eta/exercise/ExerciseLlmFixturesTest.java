package com.hydroyura.eta.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.OpenClozeContract;
import com.hydroyura.eta.exercise.application.type.SentenceTransformationContract;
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
        return new ExerciseValidator(ExerciseLlmFixtures.allContracts(), properties);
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
        var items = new com.hydroyura.eta.exercise.application.type.GapFillContract()
                .parse(ExerciseLlmFixtures.gapFillJson(count));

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
        var items = new com.hydroyura.eta.exercise.application.type.MultipleChoiceContract()
                .parse(ExerciseLlmFixtures.multipleChoiceJson(count));

        assertThat(items).hasSize(count);
        assertThat(VALIDATOR.validate(ExerciseType.MULTIPLE_CHOICE, items, presentSimple(), CefrLevel.A1, count)
                .ok()).isTrue();
        assertThat(new HashSet<>(items.stream().map(CandidateItem::sentence).toList())).hasSize(count);
    }

    @ParameterizedTest
    @ValueSource(ints = {1,
            5,
            10,
            12})
    void openClozeJsonShouldPassValidatorWithRequestedCountAndDistinctSentences(int count) {
        var items = new OpenClozeContract().parse(ExerciseLlmFixtures.openClozeJson(count));

        assertThat(items).hasSize(count);
        assertThat(VALIDATOR.validate(ExerciseType.OPEN_CLOZE, items, presentSimple(), CefrLevel.A1, count)
                .ok()).isTrue();
        assertThat(new HashSet<>(items.stream().map(CandidateItem::sentence).toList())).hasSize(count);
    }

    @ParameterizedTest
    @ValueSource(ints = {1,
            5,
            10,
            12})
    void sentenceTransformationJsonShouldPassValidatorWithRequestedCountAndDistinctSentences(int count) {
        var items = new SentenceTransformationContract().parse(
                ExerciseLlmFixtures.sentenceTransformationJson(count));

        assertThat(items).hasSize(count);
        assertThat(VALIDATOR.validate(ExerciseType.SENTENCE_TRANSFORMATION, items, presentSimple(), CefrLevel.A1,
                count).ok()).isTrue();
        assertThat(new HashSet<>(items.stream().map(CandidateItem::sentence).toList())).hasSize(count);
    }

    @ParameterizedTest
    @ValueSource(strings = {"present-simple",
            "past-simple"})
    void topicAwareNewTypeFixturesShouldPassValidatorForFreeTopics(String slug) {
        var spec = CATALOG.topicSpec(slug).orElseThrow();
        for (var type : List.of(ExerciseType.OPEN_CLOZE, ExerciseType.SENTENCE_TRANSFORMATION)) {
            var parser = type == ExerciseType.OPEN_CLOZE ? new OpenClozeContract()
                    : new SentenceTransformationContract();
            var items = parser.parse(ExerciseLlmFixtures.jsonForTopic(type, 5, slug));

            assertThat(VALIDATOR.validate(type, items, spec, CefrLevel.B1, 5).violations())
                    .as("%s fixture for %s", type, slug).isEmpty();
        }
    }

    @Test
    void shouldPutRequestedFirstItemFirstAndKeepTheRestDistinct() {
        var items = new com.hydroyura.eta.exercise.application.type.GapFillContract().parse(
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
        assertThat(ExerciseLlmFixtures.completion(ExerciseType.OPEN_CLOZE, 2).text()).doesNotContain("options")
                .contains("___");
        assertThat(ExerciseLlmFixtures.completion(ExerciseType.SENTENCE_TRANSFORMATION, 2).text())
                .contains("Rewrite").doesNotContain("options");
    }

    @Test
    void matchingShouldNotHaveLlmFixture() {
        assertThatThrownBy(() -> ExerciseLlmFixtures.json(ExerciseType.MATCHING, 5))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> ExerciseLlmFixtures.completion(ExerciseType.MATCHING, 5))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> ExerciseLlmFixtures.jsonForTopic(ExerciseType.MATCHING, 5, "present-simple"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
