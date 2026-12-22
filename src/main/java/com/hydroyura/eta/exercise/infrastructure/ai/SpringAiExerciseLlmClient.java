package com.hydroyura.eta.exercise.infrastructure.ai;

import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

/**
 * Адаптер {@link ExerciseLlmClient} на Spring AI: один вызов {@code ChatClient} с готовыми
 * сообщениями. Ничего не знает о каталоге, типах упражнений и тарифах; формат ответа не навязывает
 * ({@code responseEntity} не используется — единственный источник формата — правила типа в промпте).
 *
 * <p>Пишет метрики вызова ({@code eta.llm.call}), расход токенов и транспортные ошибки
 * ({@code eta.llm.call.errors{reason=transport}}). Разбор и проверка текста — в application.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SpringAiExerciseLlmClient implements ExerciseLlmClient {

    private static final LlmOperation OPERATION = LlmOperation.GENERATE_EXERCISE;

    private final ChatClient chatClient;

    private final MeterRegistry meterRegistry;

    private final LlmUsageRecorder llmUsageRecorder;

    @Override
    public LlmCompletion complete(LlmRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        var sample = Timer.start(meterRegistry);
        try {
            var chatResponse = chatClient.prompt()
                    .system(request.systemPrompt())
                    .user(request.userPrompt())
                    .call()
                    .chatResponse();
            recordLlmUsage(chatResponse);
            return new LlmCompletion(textOf(chatResponse));
        } catch (Exception e) {
            recordLlmError(LlmMetrics.REASON_TRANSPORT);
            log.error("LLM call failed for operation {}", OPERATION.tagValue(), e);
            throw new ExerciseGenerationException("LLM call failed for operation " + OPERATION.tagValue(), e);
        } finally {
            sample.stop(llmTimer());
        }
    }

    private static String textOf(ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null || chatResponse.getResult().getOutput() == null) {
            return "";
        }
        var text = chatResponse.getResult().getOutput().getText();
        return text == null ? "" : text;
    }

    private Timer llmTimer() {
        return Timer.builder(LlmMetrics.CALL_TIMER)
                .tag(LlmMetrics.OPERATION_TAG, OPERATION.tagValue())
                .publishPercentileHistogram()
                .register(meterRegistry);
    }

    private void recordLlmError(String reason) {
        Counter.builder(LlmMetrics.CALL_ERRORS)
                .tag(LlmMetrics.OPERATION_TAG, OPERATION.tagValue())
                .tag(LlmMetrics.REASON_TAG, reason)
                .register(meterRegistry)
                .increment();
    }

    private void recordLlmUsage(ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getMetadata() == null) {
            llmUsageRecorder.record(OPERATION, null);
            return;
        }
        var metadata = chatResponse.getMetadata();
        var usage = metadata.getUsage();
        var inputTokens = usage == null ? null : usage.getPromptTokens();
        var outputTokens = usage == null ? null : usage.getCompletionTokens();
        llmUsageRecorder.record(OPERATION, new LlmUsage(inputTokens, outputTokens, metadata.getModel()));
    }
}
