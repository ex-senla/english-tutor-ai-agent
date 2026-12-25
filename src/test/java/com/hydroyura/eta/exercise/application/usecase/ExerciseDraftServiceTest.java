package com.hydroyura.eta.exercise.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.prompt.PromptAssembler;
import com.hydroyura.eta.exercise.application.prompt.PromptResources;
import com.hydroyura.eta.exercise.application.prompt.PromptTopic;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.GapFillContract;
import com.hydroyura.eta.exercise.application.type.MultipleChoiceContract;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * T-P4-03: validation-retry цикла генерации «сборка → complete → parse → validate → draft» (design D8):
 * повтор только при {@code invalid_response}/{@code validation_failed}, транспорт не повторяется, повторы
 * ограничены {@code max-attempts} (1…3), метрики причин ошибок.
 */
class ExerciseDraftServiceTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final PromptTopic TOPIC = PromptTopic.catalog(CATALOG.findSelectable("present-simple")
            .orElseThrow(), CATALOG.topicSpec("present-simple").orElseThrow());

    private ExerciseLlmClient llm;

    private final List<LlmRequest> requests = new ArrayList<>();

    private MeterRegistry meterRegistry;

    private ExerciseDraftService service;

    @BeforeEach
    void setUp() {
        llm = mock(ExerciseLlmClient.class);
        meterRegistry = new SimpleMeterRegistry();
        service = ExerciseLlmFixtures.draftService(llm, meterRegistry);
    }

    private void respond(String text) {
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion(text);
        });
    }

    private static GenerateExerciseCommand command(ExerciseType type, String thematicTopic, String remark) {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, type, new CatalogTopic("present-simple"),
                thematicTopic, DictionaryId.generate(), "B1", Set.of(), remark);
    }

    private static GenerateExerciseCommand command(ExerciseType type) {
        return command(type, null, null);
    }

    private static GenerateExerciseCommand reviewCommand(Integer itemCount) {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                ReviewTopic.INSTANCE, null, DictionaryId.generate(), "B1", Set.of(), null, itemCount);
    }

    private static String twoSameAnswerItems() {
        return ExerciseLlmFixtures.gapFillJson(List.of(
                new ExerciseLlmFixtures.GapFillItem("She ___ (go) to work every day.", "goes"),
                new ExerciseLlmFixtures.GapFillItem("My brother ___ (go) to school by bus.", "goes")));
    }

    private static String fourItemsTwoAnswers() {
        return ExerciseLlmFixtures.gapFillJson(List.of(
                new ExerciseLlmFixtures.GapFillItem("She ___ (go) to work every day.", "goes"),
                new ExerciseLlmFixtures.GapFillItem("My brother ___ (go) to school by bus.", "goes"),
                new ExerciseLlmFixtures.GapFillItem("They ___ (play) football on Sundays.", "play"),
                new ExerciseLlmFixtures.GapFillItem("The children ___ (play) in the garden after lunch.", "play")));
    }

    @Test
    void reviewModeWithOneDueWordShouldRequireTwoItemsAndAcceptRepeatedAnswer() {
        respond(twoSameAnswerItems());

        var draft = service.generate(reviewCommand(2), PromptTopic.review(), Set.of());

        assertThat(draft.items()).hasSize(2);
        assertThat(requests.getFirst().userPrompt()).contains("Task: generate exactly 2 items.");
        assertThat(requests.getFirst().systemPrompt()).doesNotContain("=== GRAMMAR TOPIC");
        assertThat(requests.getFirst().userPrompt()).doesNotContain("Grammar topic:");
    }

    @Test
    void reviewModeWithTwoDueWordsShouldRequireFourItems() {
        respond(fourItemsTwoAnswers());

        var draft = service.generate(reviewCommand(4), PromptTopic.review(), Set.of());

        assertThat(draft.items()).hasSize(4);
        assertThat(requests.getFirst().userPrompt()).contains("Task: generate exactly 4 items.");
    }

    @Test
    void reviewModeEffectiveCountShouldBeCappedBySentenceCount() {
        respond(ExerciseLlmFixtures.gapFillJson(5));

        var draft = service.generate(reviewCommand(20), PromptTopic.review(), Set.of());

        assertThat(draft.items()).hasSize(5);
        assertThat(requests.getFirst().userPrompt()).contains("Task: generate exactly 5 items.");
    }

    @Test
    void defaultFlowWithoutItemCountShouldKeepSentenceCount() {
        respond(ExerciseLlmFixtures.gapFillJson(5));

        var draft = service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(draft.items()).hasSize(5);
        assertThat(requests.getFirst().userPrompt()).contains("Task: generate exactly 5 items.");
    }

    @Test
    void reviewModeMismatchedItemCountShouldBeRejectedByValidator() {
        respond(ExerciseLlmFixtures.gapFillJson(5));

        assertThatThrownBy(() -> service.generate(reviewCommand(2), PromptTopic.review(), Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("WRONG_COUNT");
        assertThat(requests.get(1).userPrompt()).contains("expected 2 items but found 5");
    }

    private double errorCount(String reason) {
        var counter = meterRegistry.find("eta.llm.call.errors").tag("operation", "generate_exercise")
                .tag("reason", reason).counter();
        return counter == null ? 0 : counter.count();
    }

    private ExerciseDraftService serviceWithMaxAttempts(int maxAttempts) {
        var properties = new ExerciseGenerationProperties();
        properties.setMaxAttempts(maxAttempts);
        var contracts = new ExerciseTypeContracts(List.of(new GapFillContract(), new MultipleChoiceContract()));
        var assembler = new PromptAssembler(new PromptResources(contracts), properties);
        return new ExerciseDraftService(assembler, llm, contracts, new ExerciseValidator(contracts, properties),
                properties, meterRegistry);
    }

    // ------------------------------------------------------------------ happy path

    @Test
    void shouldBuildStructuredGapFillDraft() {
        respond(ExerciseLlmFixtures.gapFillJson("Last summer, I ___ (travel) to the mountains.", "travelled", 5));

        var draft = service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(draft.content()).startsWith("1. Last summer, I ___ (travel) to the mountains.\n2. ");
        assertThat(draft.expectedAnswers()).startsWith("travelled").hasSize(5);
        assertThat(draft.items().getFirst()).isEqualTo(
                new ExerciseItem("Last summer, I ___ (travel) to the mountains.", List.of(), "travelled"));
    }

    @Test
    void shouldPopulateItemsAndLetteredContentForMultipleChoice() {
        respond(ExerciseLlmFixtures.multipleChoiceJson(5));

        var draft = service.generate(command(ExerciseType.MULTIPLE_CHOICE), TOPIC, Set.of());

        assertThat(draft.items()).hasSize(5);
        var item = draft.items().getFirst();
        assertThat(item.sentence()).contains("___");
        assertThat(item.options()).containsExactlyInAnyOrder("go", "goes", "going", "gone");
        assertThat(item.correctAnswer()).isEqualTo("goes");
        assertThat(item.options()).contains("goes");
        assertThat(draft.content()).startsWith("1. She ___ to work every day.\n").contains("goes");
        assertThat(draft.expectedAnswers()).startsWith("goes");
    }

    @Test
    void shouldCallLlmExactlyOnceAndSendFullContextInTheRequest() {
        respond(ExerciseLlmFixtures.gapFillJson(5));
        var words = Set.of(new WordData("travel", List.of("путешествовать"), "VERB"));

        service.generate(command(ExerciseType.FILL_IN_THE_BLANK, "Travel", "сделай про путешествия"), TOPIC, words);

        verify(llm, times(1)).complete(any());
        var request = requests.getFirst();
        assertThat(request.systemPrompt()).contains("=== GRAMMAR TOPIC: Present Simple ===");
        assertThat(request.userPrompt()).contains("Task: generate exactly 5 items.")
                .contains("Language level: B1 — every sentence at most 18 words.")
                .contains("General topic: Travel")
                .contains("Teacher revision feedback (apply to the new version): сделай про путешествия")
                .contains("  - travel (VERB): путешествовать")
                .doesNotContain("Previous attempt was rejected");
    }

    @Test
    void shouldNotRecordAnyErrorForValidResponse() {
        respond(ExerciseLlmFixtures.gapFillJson(5));

        service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(meterRegistry.find("eta.llm.call.errors").counters()).isEmpty();
    }

    @Test
    void shouldWorkForCustomTopicWithoutTopicLayer() {
        respond(ExerciseLlmFixtures.gapFillJson(5));

        var draft = service.generate(command(ExerciseType.FILL_IN_THE_BLANK), PromptTopic.custom("Past Perfect"),
                Set.of());

        assertThat(draft.items()).hasSize(5);
        assertThat(requests.getFirst().systemPrompt()).doesNotContain("=== GRAMMAR TOPIC");
        assertThat(requests.getFirst().userPrompt()).contains("Grammar topic: Past Perfect");
    }

    // ------------------------------------------------------------------ transport (no retry)

    @Test
    void shouldLetClientFailureThroughUnchangedWithoutRetryOrInvalidMetric() {
        var failure = new ExerciseGenerationException("AI down", new IllegalStateException("socket"));
        when(llm.complete(any())).thenThrow(failure);

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK, "Travel", null), TOPIC,
                Set.of())).isSameAs(failure);

        verify(llm, times(1)).complete(any());
        assertThat(errorCount("invalid_response")).isZero();
        assertThat(errorCount("validation_failed")).isZero();
        assertThat(errorCount("transport")).isZero(); // transport-метрику пишет адаптер порта, не сервис
    }

    // ------------------------------------------------------------------ retry (AC-V2 / AC-V3)

    @Test
    void shouldRetryInvalidResponseAndSucceedOnSecondAttempt() {
        when(llm.complete(any()))
                .thenAnswer(invocation -> {
                    requests.add(invocation.getArgument(0));
                    return new LlmCompletion("not json at all");
                })
                .thenAnswer(invocation -> {
                    requests.add(invocation.getArgument(0));
                    return new LlmCompletion(ExerciseLlmFixtures.gapFillJson(5));
                });

        var draft = service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(draft.items()).hasSize(5);
        verify(llm, times(2)).complete(any());
        assertThat(requests.getFirst().userPrompt()).doesNotContain("Previous attempt was rejected");
        assertThat(requests.get(1).userPrompt()).contains("Previous attempt was rejected")
                .contains("The response is not valid JSON");
        assertThat(errorCount("invalid_response")).isEqualTo(1);
    }

    @Test
    void shouldRetryValidationFailureAndSucceedOnSecondAttempt() {
        var invalid = ExerciseLlmFixtures.gapFillJson("She ___ to work every day.", "goes", 5);
        var valid = ExerciseLlmFixtures.gapFillJson(5);
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion(invalid);
        }).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion(valid);
        });

        var draft = service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(draft.items()).hasSize(5);
        verify(llm, times(2)).complete(any());
        assertThat(requests.get(1).userPrompt()).contains("Previous attempt was rejected")
                .contains("requires a hint");
        assertThat(errorCount("validation_failed")).isEqualTo(1);
        assertThat(errorCount("invalid_response")).isZero();
    }

    @Test
    void shouldExhaustAttemptsAndThrowWithViolationCodes() {
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion(ExerciseLlmFixtures.gapFillJson("She ___ to work every day.", "goes", 5));
        });

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK")
                .hasMessageContaining("Present Simple")
                .hasMessageContaining("violations: HINT_MISSING");

        verify(llm, times(2)).complete(any());
        assertThat(errorCount("validation_failed")).isEqualTo(2);
    }

    @Test
    void shouldNotRetryMoreThanMaxAttemptsForInvalidJson() {
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion("Sorry, I cannot do that.");
        });

        assertThatThrownBy(() -> service.generate(command(ExerciseType.MULTIPLE_CHOICE), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("invalid response");

        verify(llm, times(2)).complete(any());
        assertThat(errorCount("invalid_response")).isEqualTo(2);
    }

    // ------------------------------------------------------------------ max-attempts configuration

    @Test
    void shouldNotRetryWhenMaxAttemptsIsOne() {
        service = serviceWithMaxAttempts(1);
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion("not json");
        });

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class);

        verify(llm, times(1)).complete(any());
    }

    @Test
    void shouldRetryUpToThreeAttemptsWhenConfigured() {
        service = serviceWithMaxAttempts(3);
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion("not json");
        });

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class);

        verify(llm, times(3)).complete(any());
    }

    @Test
    void shouldRejectMaxAttemptsOutsideOneToThree() {
        assertThatThrownBy(() -> serviceWithMaxAttempts(0)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-attempts");
        assertThatThrownBy(() -> serviceWithMaxAttempts(4)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-attempts");
    }

    // ------------------------------------------------------------------ message naming

    @Test
    void invalidResponseMessageShouldNameTypeTopicAndPointOfFailure() {
        when(llm.complete(any())).thenAnswer(invocation -> {
            requests.add(invocation.getArgument(0));
            return new LlmCompletion("{\"items\":[{\"sentence\":\"I ___ home.\",\"answer\":\"\"}]}");
        });

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK")
                .hasMessageContaining("Present Simple")
                .hasMessageContaining("violations:")
                .hasMessageContaining("MISSING_FIELD");
    }
}
