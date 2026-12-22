package com.hydroyura.eta.exercise.infrastructure.ai;

import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringAiExerciseGeneratorTest {

    private ChatClient chatClient;

    private ChatClient.ChatClientRequestSpec requestSpec;

    private ChatClient.CallResponseSpec callResponseSpec;

    private SpringAiExerciseGenerator generator;

    private MeterRegistry meterRegistry;

    private LlmUsageRecorder llmUsageRecorder;

    private static final String DISPLAY_TOPIC = "Tenses and Aspects › Present › Present Simple";

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        meterRegistry = new SimpleMeterRegistry();
        llmUsageRecorder = mock(LlmUsageRecorder.class);
        generator = new SpringAiExerciseGenerator(chatClient, new ExerciseGenerationProperties(), meterRegistry,
                llmUsageRecorder);
    }

    @Test
    void shouldBuildStructuredExerciseFromResponse() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        var draft = generator.generate(command(), DISPLAY_TOPIC, words());

        assertThat(draft.content()).contains("1. Last summer, I ___ to the mountains.");
        assertThat(draft.expectedAnswers()).containsExactly("travelled");
        assertThat(draft.items()).containsExactly(
                new ExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"));
    }

    @Test
    void shouldPopulateItemsForMultipleChoice() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("I ___ home yesterday.", List.of("go", "went", "gone", "going"), "went"))));

        var draft = generator.generate(multipleChoiceCommand(), DISPLAY_TOPIC, words());

        assertThat(draft.items()).hasSize(1);
        var item = draft.items().get(0);
        assertThat(item.sentence()).contains("___");
        assertThat(item.options()).containsExactly("go", "went", "gone", "going");
        assertThat(item.correctAnswer()).isEqualTo("went");
    }

    @Test
    void shouldInsertTopicFragmentIntoSystemPrompt() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, words());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(captor.capture());
        assertThat(captor.getValue()).contains("Grammar focus: Present Simple");
        assertThat(captor.getValue()).doesNotContain("{topicGuidance}");
        assertThat(captor.getValue()).contains("level B1");
    }

    @Test
    void shouldUseBasePromptWithoutFragmentForCustomTopic() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(customTopicCommand(), "Past Simple", words());

        var systemCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(systemCaptor.capture());
        assertThat(systemCaptor.getValue()).doesNotContain("Grammar focus: Present Simple");

        var userCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userCaptor.capture());
        assertThat(userCaptor.getValue()).contains("Grammar topic: Past Simple");
        assertThat(userCaptor.getValue()).doesNotContain("General topic");
    }

    @Test
    void shouldThrowWhenChatClientThrows() {
        var cause = new RuntimeException("AI down");
        when(chatClient.prompt()).thenThrow(cause);

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasCause(cause)
                .hasMessageContaining("FILL_IN_THE_BLANK")
                .hasMessageContaining("Present Simple");
    }

    @Test
    void shouldThrowWhenResponseInvalid() {
        stubResponse(new AiExerciseResponse(List.of(new AiExerciseItem("   ", List.of(), ""))));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK")
                .hasMessageContaining("Present Simple");
    }

    @Test
    void shouldThrowWhenResponseIsNull() {
        stubResponse(null);

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK");
    }

    @Test
    void shouldThrowWhenResponseItemsEmpty() {
        stubResponse(new AiExerciseResponse(List.of()));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK");
    }

    @Test
    void shouldThrowWhenCorrectAnswerBlank() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("I ___ home yesterday.", List.of(), "   "))));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK")
                .hasMessageContaining("Present Simple");
    }

    @Test
    void shouldThrowWhenFillInTheBlankHasOptions() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("I ___ home yesterday.", List.of("went"), "went"))));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK")
                .hasMessageContaining("Present Simple");
    }

    @Test
    void shouldThrowWhenMultipleChoiceHasWrongOptionCount() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("I ___ home yesterday.", List.of("go", "went", "gone"), "went"))));

        assertThatThrownBy(() -> generator.generate(multipleChoiceCommand(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("MULTIPLE_CHOICE")
                .hasMessageContaining("Present Simple");
    }

    @Test
    void shouldThrowWhenMultipleChoiceAnswerNotInOptions() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("I ___ home yesterday.", List.of("go", "went", "gone", "going"), "came"))));

        assertThatThrownBy(() -> generator.generate(multipleChoiceCommand(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining("MULTIPLE_CHOICE")
                .hasMessageContaining("Present Simple");
    }

    @Test
    void shouldRenderTranslationsInStoredOrderInVocabularyBlock() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("I read a ___ yesterday.", List.of(), "book"))));

        generator.generate(command(), DISPLAY_TOPIC,
                Set.of(new WordData("book", List.of("книга", "том"), "NOUN")));

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(captor.capture());
        assertThat(captor.getValue()).contains("book (NOUN): книга, том");
    }

    @Test
    void shouldProduceDeterministicVocabularyBlockRegardlessOfIterationOrder() {
        var first = new LinkedHashSet<WordData>();
        first.add(new WordData("cherry", List.of("вишня"), "NOUN"));
        first.add(new WordData("apple", List.of("яблоко"), "NOUN"));
        first.add(new WordData("banana", List.of("банан"), "NOUN"));
        var second = new LinkedHashSet<WordData>();
        second.add(new WordData("banana", List.of("банан"), "NOUN"));
        second.add(new WordData("cherry", List.of("вишня"), "NOUN"));
        second.add(new WordData("apple", List.of("яблоко"), "NOUN"));

        var userMessage = captureUserMessagesFor(first, second);

        assertThat(userMessage.get(0)).isEqualTo(userMessage.get(1));
        var message = userMessage.get(0);
        assertThat(message.indexOf("  - apple")).isLessThan(message.indexOf("  - banana"));
        assertThat(message.indexOf("  - banana")).isLessThan(message.indexOf("  - cherry"));
    }

    @Test
    void shouldBreakTieOnExactValueWhenWordsDifferOnlyByCase() {
        var first = new LinkedHashSet<WordData>();
        first.add(new WordData("book", List.of("книга"), "NOUN"));
        first.add(new WordData("Book", List.of("книга"), "NOUN"));
        var second = new LinkedHashSet<WordData>();
        second.add(new WordData("Book", List.of("книга"), "NOUN"));
        second.add(new WordData("book", List.of("книга"), "NOUN"));

        var userMessage = captureUserMessagesFor(first, second);

        assertThat(userMessage.get(0)).isEqualTo(userMessage.get(1));
        var message = userMessage.get(0);
        assertThat(message.indexOf("  - Book (NOUN)")).isLessThan(message.indexOf("  - book (NOUN)"));
    }

    @Test
    void shouldSendNoVocabularyBlockWhenWordsEmpty() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, Set.of());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(captor.capture());
        assertThat(captor.getValue()).contains("Target vocabulary: none");
        assertThat(captor.getValue()).doesNotContain("Target vocabulary (context only");
    }

    @Test
    void shouldThrowWhenWordsEmptyAndChatClientThrows() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, Set.of()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasCauseInstanceOf(RuntimeException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK");
    }

    @Test
    void shouldIncludeGeneralTopicInUserMessageWhenThematicTopicPresent() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(thematicCommand(), DISPLAY_TOPIC, words());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(captor.capture());
        var userMessage = captor.getValue();
        assertThat(userMessage).contains("Grammar topic: Tenses and Aspects › Present › Present Simple");
        assertThat(userMessage).contains("General topic: Travel");
        assertThat(userMessage.indexOf("General topic:")).isGreaterThan(userMessage.indexOf("Grammar topic:"));
        assertThat(userMessage.indexOf("General topic:")).isLessThan(userMessage.indexOf("Target vocabulary"));
    }

    @Test
    void shouldNotIncludeGeneralTopicWhenThematicTopicBlank() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, words());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(captor.capture());
        assertThat(captor.getValue()).doesNotContain("General topic");
    }

    @Test
    void shouldThrowWithGeneralTopicWhenThematicTopicPresent() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        assertThatThrownBy(() -> generator.generate(thematicCommand(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasCauseInstanceOf(RuntimeException.class);
    }

    @Test
    void shouldThrowWithoutGeneralTopicWhenThematicTopicAbsent() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasCauseInstanceOf(RuntimeException.class);
    }

    @Test
    void shouldRecordTimerForSuccessfulGeneration() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, words());

        var timer = meterRegistry.find("eta.llm.call").tag("operation", "generate_exercise").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
    }

    @Test
    void shouldRecordTransportErrorAndTimerForFailedCall() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class);

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "generate_exercise").tag("reason", "transport").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);

        var timer = meterRegistry.find("eta.llm.call").tag("operation", "generate_exercise").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
    }

    @Test
    void shouldRecordInvalidResponseError() {
        stubResponse(new AiExerciseResponse(List.of()));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class);

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "generate_exercise").tag("reason", "invalid_response").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    private void stubResponse(AiExerciseResponse response) {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        var entity = responseEntity(response);
        when(callResponseSpec.responseEntity(AiExerciseResponse.class)).thenReturn(entity);
    }

    private ResponseEntity<ChatResponse, AiExerciseResponse> responseEntity(AiExerciseResponse response) {
        var chatResponse = mock(ChatResponse.class);
        var metadata = mock(ChatResponseMetadata.class);
        var usage = mock(Usage.class);
        when(usage.getPromptTokens()).thenReturn(1000);
        when(usage.getCompletionTokens()).thenReturn(250);
        when(metadata.getUsage()).thenReturn(usage);
        when(metadata.getModel()).thenReturn("deepseek-chat");
        when(chatResponse.getMetadata()).thenReturn(metadata);
        return new ResponseEntity<>(chatResponse, response);
    }

    @Test
    void shouldIncludeRemarkInUserMessage() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(commandWithRemark(), DISPLAY_TOPIC, words());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(captor.capture());
        assertThat(captor.getValue()).contains("Teacher revision feedback");
        assertThat(captor.getValue()).contains("сделай предложения про путешествия");
    }

    @Test
    void shouldNotIncludeRemarkWhenAbsent() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, words());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(captor.capture());
        assertThat(captor.getValue()).doesNotContain("Teacher revision feedback");
    }

    @Test
    void shouldRecordUsageForSuccessfulGeneration() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, words());

        verify(llmUsageRecorder).record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));
    }

    @Test
    void shouldRecordUsageForInvalidResponseBeforeValidation() {
        stubResponse(new AiExerciseResponse(List.of()));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class);

        verify(llmUsageRecorder).record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));
    }

    @Test
    void shouldNotRecordUsageOnTransportFailure() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        assertThatThrownBy(() -> generator.generate(command(), DISPLAY_TOPIC, words()))
                .isInstanceOf(ExerciseGenerationException.class);

        verify(llmUsageRecorder, never()).record(any(), any());
    }

    @Test
    void shouldUseCefrLevelFromCommandInSystemPrompt() {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));

        generator.generate(command(), DISPLAY_TOPIC, words());

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(captor.capture());
        assertThat(captor.getValue()).contains("level B1");
    }

    private GenerateExerciseCommand commandWithRemark() {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"),
                null, DictionaryId.generate(), "B1", Set.of(), "сделай предложения про путешествия");
    }

    private GenerateExerciseCommand command() {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"),
                null, DictionaryId.generate(), "B1", Set.of());
    }

    private GenerateExerciseCommand multipleChoiceCommand() {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.MULTIPLE_CHOICE,
                new CatalogTopic("present-simple"),
                null, DictionaryId.generate(), "B1", Set.of());
    }

    private GenerateExerciseCommand customTopicCommand() {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Past Simple"),
                null, DictionaryId.generate(), "B1", Set.of());
    }

    private GenerateExerciseCommand thematicCommand() {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"),
                "Travel", DictionaryId.generate(), "B1", Set.of());
    }

    private List<String> captureUserMessagesFor(Set<WordData> first, Set<WordData> second) {
        stubResponse(new AiExerciseResponse(List.of(
                new AiExerciseItem("Last summer, I ___ to the mountains.", List.of(), "travelled"))));
        generator.generate(command(), DISPLAY_TOPIC, first);
        generator.generate(command(), DISPLAY_TOPIC, second);

        var captor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec, org.mockito.Mockito.times(2)).user(captor.capture());
        return captor.getAllValues();
    }

    private Set<WordData> words() {
        return Set.of(new WordData("travel", List.of("путешествовать"), "VERB"));
    }
}
