package com.hydroyura.eta.exercise.infrastructure.ai;

import com.hydroyura.eta.exercise.application.port.CustomTopicValidator;
import com.hydroyura.eta.exercise.application.port.TopicValidationVerdict;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

/**
 * LLM-адаптер валидации «Своей темы» на Spring AI.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SpringAiTopicValidator implements CustomTopicValidator {

    private static final String PROMPT_PATH = "/exercise/prompts/topic-validation-system.txt";

    private final ChatClient chatClient;

    private final GrammarTopicCatalog catalog;

    private final MeterRegistry meterRegistry;

    private final LlmUsageRecorder llmUsageRecorder;

    @Override
    public Optional<TopicValidationVerdict> validate(String rawTopic) {
        var systemPrompt = loadPrompt();
        var userMessage = buildUserMessage(rawTopic);

        var sample = Timer.start(meterRegistry);
        AiTopicValidationResponse response;
        try {
            var responseEntity = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userMessage)
                    .call()
                    .responseEntity(AiTopicValidationResponse.class);
            response = responseEntity.entity();
            recordLlmUsage(LlmOperation.VALIDATE_TOPIC, responseEntity.response());
        } catch (Exception e) {
            recordLlmError(LlmOperation.VALIDATE_TOPIC, LlmMetrics.REASON_TRANSPORT);
            log.error("AI topic validation failed for '{}'", rawTopic, e);
            return Optional.empty();
        } finally {
            sample.stop(llmTimer(LlmOperation.VALIDATE_TOPIC));
        }

        if (response == null) {
            recordLlmError(LlmOperation.VALIDATE_TOPIC, LlmMetrics.REASON_INVALID_RESPONSE);
            log.warn("AI topic validation returned null for '{}'", rawTopic);
            return Optional.empty();
        }

        var canonicalName = response.canonicalName() == null ? "" : response.canonicalName().trim();
        var matchedSlug = response.matchedCatalogTopic();
        if (matchedSlug != null && matchedSlug.isBlank()) {
            matchedSlug = null;
        }

        return Optional.of(new TopicValidationVerdict(
                Boolean.TRUE.equals(response.valid()),
                canonicalName,
                matchedSlug,
                response.reason()));
    }

    private String buildUserMessage(String rawTopic) {
        var active = catalog.visibleLeaves().stream()
                .map(topic -> topic.slug() + " — " + topic.name())
                .collect(Collectors.joining("\n"));
        return "Raw topic: " + rawTopic
                + "\n\nAvailable ACTIVE catalog topics (slug — name):\n" + active;
    }

    private Timer llmTimer(LlmOperation operation) {
        return Timer.builder(LlmMetrics.CALL_TIMER)
                .tag(LlmMetrics.OPERATION_TAG, operation.tagValue())
                .publishPercentileHistogram()
                .register(meterRegistry);
    }

    private void recordLlmError(LlmOperation operation, String reason) {
        Counter.builder(LlmMetrics.CALL_ERRORS)
                .tag(LlmMetrics.OPERATION_TAG, operation.tagValue())
                .tag(LlmMetrics.REASON_TAG, reason)
                .register(meterRegistry)
                .increment();
    }

    private void recordLlmUsage(LlmOperation operation, ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getMetadata() == null) {
            llmUsageRecorder.record(operation, null);
            return;
        }
        var metadata = chatResponse.getMetadata();
        var usage = metadata.getUsage();
        var inputTokens = usage == null ? null : usage.getPromptTokens();
        var outputTokens = usage == null ? null : usage.getCompletionTokens();
        llmUsageRecorder.record(operation, new LlmUsage(inputTokens, outputTokens, metadata.getModel()));
    }

    private static String loadPrompt() {
        try (var in = SpringAiTopicValidator.class.getResourceAsStream(PROMPT_PATH)) {
            if (in == null) {
                throw new IllegalStateException("Prompt resource not found: " + PROMPT_PATH);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load prompt: " + PROMPT_PATH, e);
        }
    }
}
