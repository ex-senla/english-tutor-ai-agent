package com.hydroyura.eta.shared.infrastructure.metrics;

import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

/**
 * Единая точка записи счётчиков токенов и стоимости LLM-вызовов.
 *
 * <p>Записывает {@code eta.llm.tokens} (теги {@code operation} × {@code direction}) и
 * {@code eta.llm.cost} (теги {@code operation} × {@code model}). Зависит только от Micrometer и
 * собственных типов из {@code shared.api}; извлечение {@code LlmUsage} из Spring AI-метаданных
 * остаётся в адаптерах модулей exercise/dictionary.</p>
 *
 * <p>Отсутствие usage или null-токенов не фейлит операцию: в лог пишется WARN, счётчики
 * инкрементируются нулём (метры создаются, значения не растут).</p>
 */
@Slf4j
public class LlmUsageRecorder {

    private static final double TOKENS_PER_MILLION = 1_000_000.0;

    private static final String UNKNOWN_MODEL = "unknown";

    private final MeterRegistry meterRegistry;

    private final LlmCostProperties costProperties;

    private final String fallbackModel;

    public LlmUsageRecorder(MeterRegistry meterRegistry, LlmCostProperties costProperties, String fallbackModel) {
        this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
        this.costProperties = Objects.requireNonNull(costProperties, "costProperties must not be null");
        this.fallbackModel = fallbackModel;
    }

    /**
     * Записывает токены и стоимость одного LLM-вызова.
     *
     * @param operation операция из лексики {@link LlmOperation}
     * @param usage     извлечённые usage/model либо {@code null}
     */
    public void record(LlmOperation operation, LlmUsage usage) {
        Objects.requireNonNull(operation, "operation must not be null");

        if (usage == null) {
            log.warn("LLM usage is absent for operation={}; recording zero tokens/cost", operation.tagValue());
            recordTokens(operation, 0, 0);
            recordCost(operation, resolveModel(null), 0, 0);
            return;
        }

        var inputTokens = usage.inputTokens();
        var outputTokens = usage.outputTokens();
        var model = resolveModel(usage.model());

        if (inputTokens == null || outputTokens == null) {
            log.warn("Partial LLM usage for operation={}, model={}: input={}, output={}; missing tokens recorded as 0",
                    operation.tagValue(), model, inputTokens, outputTokens);
        }

        var input = zeroIfNull(inputTokens);
        var output = zeroIfNull(outputTokens);
        recordTokens(operation, input, output);
        recordCost(operation, model, input, output);
    }

    private void recordTokens(LlmOperation operation, int inputTokens, int outputTokens) {
        tokensCounter(operation, LlmMetrics.DIRECTION_INPUT).increment(inputTokens);
        tokensCounter(operation, LlmMetrics.DIRECTION_OUTPUT).increment(outputTokens);
    }

    private void recordCost(LlmOperation operation, String model, int inputTokens, int outputTokens) {
        var price = priceFor(model);
        var cost = inputTokens / TOKENS_PER_MILLION * price.getInput().doubleValue()
                + outputTokens / TOKENS_PER_MILLION * price.getOutput().doubleValue();
        costCounter(operation, model).increment(cost);
    }

    private Counter tokensCounter(LlmOperation operation, String direction) {
        return Counter.builder(LlmMetrics.TOKENS)
                .tag(LlmMetrics.OPERATION_TAG, operation.tagValue())
                .tag(LlmMetrics.DIRECTION_TAG, direction)
                .register(meterRegistry);
    }

    private Counter costCounter(LlmOperation operation, String model) {
        return Counter.builder(LlmMetrics.COST)
                .tag(LlmMetrics.OPERATION_TAG, operation.tagValue())
                .tag(LlmMetrics.MODEL_TAG, model)
                .register(meterRegistry);
    }

    private LlmCostProperties.ModelPrice priceFor(String model) {
        var explicit = costProperties.getModels() == null ? null : costProperties.getModels().get(model);
        if (explicit != null) {
            return explicit;
        }
        var fallback = costProperties.getDefault();
        return fallback == null ? new LlmCostProperties.ModelPrice() : fallback;
    }

    private String resolveModel(String model) {
        if (model != null && !model.isBlank()) {
            return model.trim();
        }
        if (fallbackModel != null && !fallbackModel.isBlank()) {
            return fallbackModel.trim();
        }
        return UNKNOWN_MODEL;
    }

    private static int zeroIfNull(Integer value) {
        return value == null ? 0 : value;
    }
}
