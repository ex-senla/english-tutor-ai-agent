package com.hydroyura.eta.exercise.infrastructure.ai;

import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringAiTopicValidatorTest {

    private ChatClient chatClient;

    private ChatClient.ChatClientRequestSpec requestSpec;

    private ChatClient.CallResponseSpec callResponseSpec;

    private SpringAiTopicValidator validator;

    private MeterRegistry meterRegistry;

    private LlmUsageRecorder llmUsageRecorder;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        meterRegistry = new SimpleMeterRegistry();
        llmUsageRecorder = mock(LlmUsageRecorder.class);
        validator = new SpringAiTopicValidator(chatClient,
                new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json"), meterRegistry,
                llmUsageRecorder);
    }

    @Test
    void shouldMapVerdict() {
        stubResponse(new AiTopicValidationResponse(true, "Past Simple", "past-simple", null));

        var result = validator.validate("past simple");

        assertThat(result).isPresent();
        assertThat(result.get().valid()).isTrue();
        assertThat(result.get().canonicalName()).isEqualTo("Past Simple");
        assertThat(result.get().matchedCatalogTopic()).isEqualTo("past-simple");
    }

    @Test
    void shouldListOnlyVisibleLeavesInUserMessage() {
        stubResponse(new AiTopicValidationResponse(true, "Past Simple", "past-simple", null));

        validator.validate("past simple");

        var userMessage = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userMessage.capture());
        var lines = userMessage.getValue().lines().toList();
        assertThat(lines).contains(
                "present-simple — Present Simple", "present-continuous — Present Continuous",
                "past-simple — Past Simple");
        assertThat(userMessage.getValue())
                .as("sections and hidden drafts must not be offered for matching")
                .doesNotContain("tenses-and-aspects —", "present — ", "past — ")
                .doesNotContain("future-simple —", "past-perfect-continuous —");
    }

    @Test
    void shouldReturnEmptyOnChatClientFailure() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        assertThat(validator.validate("past simple")).isEmpty();
    }

    @Test
    void shouldReturnEmptyOnNullResponse() {
        stubResponse(null);

        assertThat(validator.validate("past simple")).isEmpty();
    }

    @Test
    void shouldRecordTransportErrorOnChatClientFailure() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        validator.validate("past simple");

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "validate_topic").tag("reason", "transport").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void shouldRecordInvalidResponseErrorOnNullResponse() {
        stubResponse(null);

        validator.validate("past simple");

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "validate_topic").tag("reason", "invalid_response").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    private void stubResponse(AiTopicValidationResponse response) {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        var entity = responseEntity(response);
        when(callResponseSpec.responseEntity(AiTopicValidationResponse.class)).thenReturn(entity);
    }

    private ResponseEntity<ChatResponse, AiTopicValidationResponse> responseEntity(AiTopicValidationResponse response) {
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
    void shouldRecordUsageForSuccessfulValidation() {
        stubResponse(new AiTopicValidationResponse(true, "Past Simple", "past-simple", null));

        validator.validate("past simple");

        verify(llmUsageRecorder).record(LlmOperation.VALIDATE_TOPIC, new LlmUsage(1000, 250, "deepseek-chat"));
    }
}
