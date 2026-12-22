package com.hydroyura.eta.exercise.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * T-P3-02: адаптер на настоящем {@code DefaultChatClient} и «ловящем» {@code ChatModel} (без Spring-контекста).
 * Закрепляет допущения A6–A8 дизайна: {@code .system()} заменяет {@code defaultSystem}, нет добавки формата
 * от {@code responseEntity}, скобки в тексте проходят дословно.
 */
class SpringAiExerciseLlmClientTest {

    private static final String DEFAULT_SYSTEM = "DEFAULT SYSTEM FROM AI CONFIG";

    private ChatModel chatModel;

    private final List<Prompt> prompts = new ArrayList<>();

    private MeterRegistry meterRegistry;

    private LlmUsageRecorder usageRecorder;

    private SpringAiExerciseLlmClient client;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class);
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        meterRegistry = new SimpleMeterRegistry();
        usageRecorder = mock(LlmUsageRecorder.class);
        var chatClient = ChatClient.builder(chatModel).defaultSystem(DEFAULT_SYSTEM).build();
        client = new SpringAiExerciseLlmClient(chatClient, meterRegistry, usageRecorder);
    }

    @Test
    void shouldReturnCompletionTextAndRecordUsageAndTimer() {
        stubCompletion("{\"items\":[]}");

        var completion = client.complete(new LlmRequest("SYSTEM", "USER"));

        assertThat(completion.text()).isEqualTo("{\"items\":[]}");
        verify(usageRecorder).record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));
        var timer = meterRegistry.find("eta.llm.call").tag("operation", "generate_exercise").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(meterRegistry.find("eta.llm.call.errors").counters()).isEmpty();
    }

    @Test
    void perRequestSystemShouldReplaceDefaultSystemOfChatClient() {
        stubCompletion("{}");

        client.complete(new LlmRequest("COLLECTED SYSTEM", "USER TEXT"));

        var prompt = prompts.getFirst();
        var systemMessages = prompt.getInstructions().stream()
                .filter(message -> message.getMessageType() == MessageType.SYSTEM).toList();
        assertThat(systemMessages).hasSize(1);
        assertThat(systemMessages.getFirst().getText()).isEqualTo("COLLECTED SYSTEM")
                .doesNotContain(DEFAULT_SYSTEM);
        var userMessages = prompt.getInstructions().stream()
                .filter(message -> message.getMessageType() == MessageType.USER).toList();
        assertThat(userMessages).hasSize(1);
        assertThat(userMessages.getFirst().getText()).isEqualTo("USER TEXT");
    }

    @Test
    void shouldNotAppendStructuredOutputFormatInstructions() {
        stubCompletion("{}");

        client.complete(new LlmRequest("SYSTEM", "USER"));

        var texts = prompts.getFirst().getInstructions().stream().map(m -> m.getText()).toList();
        assertThat(texts).containsExactlyInAnyOrder("SYSTEM", "USER");
        assertThat(prompts.getFirst().getContents()).doesNotContain("JSON Schema").doesNotContain("$schema");
    }

    @Test
    void shouldPassCurlyBracesVerbatimBecauseNoTemplateParamsAreUsed() {
        stubCompletion("{}");
        var system = "Format: {\"items\":[{\"sentence\":\"She ___ (go)\",\"answer\":\"goes\"}]} {x}";
        var user = "Teacher revision feedback: use {name} and {\"a\":1}";

        client.complete(new LlmRequest(system, user));

        var texts = prompts.getFirst().getInstructions().stream().map(m -> m.getText()).toList();
        assertThat(texts).containsExactlyInAnyOrder(system, user);
    }

    @Test
    void shouldWrapProviderFailureWithCauseAndRecordTransportError() {
        var cause = new IllegalStateException("AI down");
        when(chatModel.call(any(Prompt.class))).thenThrow(cause);

        assertThatThrownBy(() -> client.complete(new LlmRequest("SYSTEM", "USER")))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasCause(cause);

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "generate_exercise").tag("reason", "transport").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
        var timer = meterRegistry.find("eta.llm.call").tag("operation", "generate_exercise").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
        verify(usageRecorder, never()).record(any(), any());
    }

    @Test
    void shouldReturnEmptyTextWhenProviderRepliesWithoutContentAndStillRecordUsage() {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            prompts.add(invocation.getArgument(0));
            return new ChatResponse(List.of(new Generation(new AssistantMessage((String) null))), metadata());
        });

        var completion = client.complete(new LlmRequest("SYSTEM", "USER"));

        assertThat(completion.text()).isEmpty();
        verify(usageRecorder).record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));
        assertThat(meterRegistry.find("eta.llm.call.errors").counters()).isEmpty();
    }

    @Test
    void shouldReturnEmptyTextWhenResponseHasNoGenerations() {
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(), metadata()));

        var completion = client.complete(new LlmRequest("SYSTEM", "USER"));

        assertThat(completion.text()).isEmpty();
        verify(usageRecorder).record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));
    }

    private void stubCompletion(String text) {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            prompts.add(invocation.getArgument(0));
            return new ChatResponse(List.of(new Generation(new AssistantMessage(text))), metadata());
        });
    }

    private static ChatResponseMetadata metadata() {
        return ChatResponseMetadata.builder().usage(new DefaultUsage(1000, 250)).model("deepseek-chat").build();
    }
}
