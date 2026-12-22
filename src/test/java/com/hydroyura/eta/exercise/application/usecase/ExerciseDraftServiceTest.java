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
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.prompt.PromptTopic;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T-P3-07: одна попытка «сборка → complete → parse → StructureCheck → ExerciseDraft» на реальных контрактах и
 * подставном порте LLM. Принимает на себя кейсы invalid/метрик старого {@code SpringAiExerciseGeneratorTest}.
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

    private double invalidResponseCount() {
        var counter = meterRegistry.find("eta.llm.call.errors").tag("operation", "generate_exercise")
                .tag("reason", "invalid_response").counter();
        return counter == null ? 0 : counter.count();
    }

    private double transportCount() {
        var counter = meterRegistry.find("eta.llm.call.errors").tag("operation", "generate_exercise")
                .tag("reason", "transport").counter();
        return counter == null ? 0 : counter.count();
    }

    // ------------------------------------------------------------------ happy path

    @Test
    void shouldBuildStructuredGapFillDraft() {
        respond(ExerciseLlmFixtures.gapFillJson("Last summer, I ___ (travel) to the mountains.", "travelled", 2));

        var draft = service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(draft.content()).startsWith("1. Last summer, I ___ (travel) to the mountains.\n2. ");
        assertThat(draft.expectedAnswers()).startsWith("travelled").hasSize(2);
        assertThat(draft.items().getFirst()).isEqualTo(
                new ExerciseItem("Last summer, I ___ (travel) to the mountains.", List.of(), "travelled"));
    }

    @Test
    void shouldPopulateItemsAndLetteredContentForMultipleChoice() {
        respond(ExerciseLlmFixtures.multipleChoiceJson(2));

        var draft = service.generate(command(ExerciseType.MULTIPLE_CHOICE), TOPIC, Set.of());

        assertThat(draft.items()).hasSize(2);
        var item = draft.items().getFirst();
        assertThat(item.sentence()).contains("___");
        assertThat(item.options()).containsExactly("go", "goes", "going", "gone");
        assertThat(item.correctAnswer()).isEqualTo("goes");
        assertThat(draft.content()).startsWith("1. She ___ to work every day.\nA) go\nB) goes\nC) going\nD) gone\n2. ");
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
                .contains("  - travel (VERB): путешествовать");
    }

    @Test
    void shouldNotRecordAnyErrorForValidResponse() {
        respond(ExerciseLlmFixtures.gapFillJson(5));

        service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of());

        assertThat(meterRegistry.find("eta.llm.call.errors").counters()).isEmpty();
    }

    // ------------------------------------------------------------------ transport

    @Test
    void shouldLetClientFailureThroughUnchangedWithoutInvalidResponseMetric() {
        var failure = new ExerciseGenerationException("AI down", new IllegalStateException("socket"));
        when(llm.complete(any())).thenThrow(failure);

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK, "Travel", null), TOPIC,
                Set.of())).isSameAs(failure);

        assertThat(invalidResponseCount()).isZero();
        assertThat(transportCount()).isZero(); // transport-метрику пишет адаптер порта, не сервис
    }

    // ------------------------------------------------------------------ invalid responses (reason=invalid_response)

    static Stream<Arguments> invalidResponses() {
        return Stream.of(
                Arguments.of("empty completion", ExerciseType.FILL_IN_THE_BLANK, ""),
                Arguments.of("prose instead of JSON", ExerciseType.FILL_IN_THE_BLANK, "Sorry, I cannot do that."),
                Arguments.of("truncated JSON", ExerciseType.MULTIPLE_CHOICE, "{\"items\":[{\"sentence\":\"I ___"),
                Arguments.of("no items key", ExerciseType.FILL_IN_THE_BLANK, "{\"exercises\":[]}"),
                Arguments.of("empty items", ExerciseType.FILL_IN_THE_BLANK, "{\"items\":[]}"),
                Arguments.of("blank sentence and answer", ExerciseType.FILL_IN_THE_BLANK,
                        "{\"items\":[{\"sentence\":\"   \",\"answer\":\"\"}]}"),
                Arguments.of("blank answer", ExerciseType.FILL_IN_THE_BLANK,
                        "{\"items\":[{\"sentence\":\"I ___ home yesterday.\",\"answer\":\"   \"}]}"),
                Arguments.of("options in gap fill", ExerciseType.FILL_IN_THE_BLANK,
                        "{\"items\":[{\"sentence\":\"I ___ home yesterday.\",\"options\":[\"went\"],"
                                + "\"answer\":\"went\"}]}"),
                Arguments.of("three options in multiple choice", ExerciseType.MULTIPLE_CHOICE,
                        "{\"items\":[{\"sentence\":\"I ___ home yesterday.\",\"options\":[\"go\",\"went\",\"gone\"],"
                                + "\"answer\":\"went\"}]}"),
                Arguments.of("answer not among options", ExerciseType.MULTIPLE_CHOICE,
                        "{\"items\":[{\"sentence\":\"I ___ home yesterday.\","
                                + "\"options\":[\"go\",\"went\",\"gone\",\"going\"],\"answer\":\"came\"}]}"),
                Arguments.of("old correctAnswer key", ExerciseType.FILL_IN_THE_BLANK,
                        "{\"items\":[{\"sentence\":\"I ___ home yesterday.\",\"correctAnswer\":\"went\"}]}"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidResponses")
    void shouldRejectInvalidResponseWithControlledErrorAndMetricOnSingleAttempt(String name, ExerciseType type,
            String completion) {
        respond(completion);

        assertThatThrownBy(() -> service.generate(command(type), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining(type.name())
                .hasMessageContaining("Present Simple");

        assertThat(invalidResponseCount()).isEqualTo(1);
        assertThat(transportCount()).isZero();
        verify(llm, times(1)).complete(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"FILL_IN_THE_BLANK",
            "MULTIPLE_CHOICE"})
    void invalidResponseMessageShouldNamePointOfFailure(String typeName) {
        respond("{\"items\":[{\"sentence\":\"I ___ home.\",\"answer\":\"\"}]}");

        assertThatThrownBy(() -> service.generate(command(ExerciseType.valueOf(typeName)), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("item 1");
    }

    @Test
    void shouldKeepParseFailureAsCause() {
        respond("not json at all");

        assertThatThrownBy(() -> service.generate(command(ExerciseType.FILL_IN_THE_BLANK), TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("no JSON object");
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
}
