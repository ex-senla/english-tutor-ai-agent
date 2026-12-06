package com.hydroyura.eta.shared.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;

import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LlmUsageRecorderTest {

    private SimpleMeterRegistry meterRegistry;

    private LlmCostProperties costProperties;

    private LlmUsageRecorder recorder;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        costProperties = new LlmCostProperties();
        costProperties.getDefault().setInput(BigDecimal.ZERO);
        costProperties.getDefault().setOutput(BigDecimal.ZERO);

        var deepseek = new LlmCostProperties.ModelPrice();
        deepseek.setInput(new BigDecimal("10"));
        deepseek.setOutput(new BigDecimal("40"));
        costProperties.getModels().put("deepseek-chat", deepseek);

        recorder = new LlmUsageRecorder(meterRegistry, costProperties, "deepseek-chat");
    }

    @Test
    void shouldRecordInputAndOutputTokens() {
        recorder.record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));

        assertThat(tokens("generate_exercise", "input")).isEqualTo(1000);
        assertThat(tokens("generate_exercise", "output")).isEqualTo(250);
    }

    @Test
    void shouldRecordCostForModelSpecificPrice() {
        recorder.record(LlmOperation.GENERATE_EXERCISE, new LlmUsage(1000, 250, "deepseek-chat"));

        // 1000/1e6 * 10 + 250/1e6 * 40 = 0.01 + 0.01 = 0.02
        assertThat(cost("generate_exercise", "deepseek-chat")).isCloseTo(0.02, within(1e-9));
    }

    @Test
    void shouldUseModelSpecificPriceInsteadOfDefault() {
        costProperties.getDefault().setInput(new BigDecimal("99"));
        costProperties.getDefault().setOutput(new BigDecimal("99"));

        recorder.record(LlmOperation.TRANSLATE_WORD, new LlmUsage(1000, 250, "deepseek-chat"));

        assertThat(cost("translate_word", "deepseek-chat")).isCloseTo(0.02, within(1e-9));
    }

    @Test
    void shouldUseDefaultPriceForUnknownModel() {
        costProperties.getDefault().setInput(new BigDecimal("10"));
        costProperties.getDefault().setOutput(new BigDecimal("40"));

        recorder.record(LlmOperation.VALIDATE_TOPIC, new LlmUsage(1000, 250, "gpt-4o"));

        assertThat(cost("validate_topic", "gpt-4o")).isCloseTo(0.02, within(1e-9));
    }

    @Test
    void shouldRecordZeroCostWhenDefaultPriceIsZero() {
        recorder.record(LlmOperation.SUGGEST_POS_TRANSLATIONS, new LlmUsage(1000, 250, "gpt-4o"));

        assertThat(cost("suggest_pos_translations", "gpt-4o")).isZero();
    }

    @Test
    void shouldRecordZeroTokensAndCostForNullUsageWithoutThrowing() {
        assertThatCode(() -> recorder.record(LlmOperation.GENERATE_EXERCISE, null)).doesNotThrowAnyException();

        assertThat(tokens("generate_exercise", "input")).isZero();
        assertThat(tokens("generate_exercise", "output")).isZero();
        assertThat(cost("generate_exercise", "deepseek-chat")).isZero();
    }

    @Test
    void shouldTreatNullInputTokensAsZero() {
        recorder.record(LlmOperation.TRANSLATE_WORD, new LlmUsage(null, 250, "deepseek-chat"));

        assertThat(tokens("translate_word", "input")).isZero();
        assertThat(tokens("translate_word", "output")).isEqualTo(250);
        assertThat(cost("translate_word", "deepseek-chat")).isCloseTo(0.01, within(1e-9));
    }

    @Test
    void shouldTreatNullOutputTokensAsZero() {
        recorder.record(LlmOperation.TRANSLATE_WORD, new LlmUsage(1000, null, "deepseek-chat"));

        assertThat(tokens("translate_word", "input")).isEqualTo(1000);
        assertThat(tokens("translate_word", "output")).isZero();
        assertThat(cost("translate_word", "deepseek-chat")).isCloseTo(0.01, within(1e-9));
    }

    @Test
    void shouldFallbackToConfiguredModelWhenUsageModelIsNull() {
        recorder.record(LlmOperation.VALIDATE_TOPIC, new LlmUsage(1000, 250, null));

        assertThat(cost("validate_topic", "deepseek-chat")).isCloseTo(0.02, within(1e-9));
    }

    @Test
    void shouldFallbackToConfiguredModelWhenUsageModelIsBlank() {
        recorder.record(LlmOperation.VALIDATE_TOPIC, new LlmUsage(1000, 250, "   "));

        assertThat(cost("validate_topic", "deepseek-chat")).isCloseTo(0.02, within(1e-9));
    }

    @Test
    void shouldUseUnknownModelWhenNoFallbackConfigured() {
        costProperties.getDefault().setInput(new BigDecimal("10"));
        costProperties.getDefault().setOutput(new BigDecimal("40"));
        var recorderWithoutFallback = new LlmUsageRecorder(meterRegistry, costProperties, null);

        recorderWithoutFallback.record(LlmOperation.VALIDATE_TOPIC, new LlmUsage(1000, 250, null));

        assertThat(cost("validate_topic", "unknown")).isCloseTo(0.02, within(1e-9));
    }

    private double tokens(String operation, String direction) {
        var counter = meterRegistry.find("eta.llm.tokens")
                .tag("operation", operation)
                .tag("direction", direction)
                .counter();
        return counter == null ? 0 : counter.count();
    }

    private double cost(String operation, String model) {
        var counter = meterRegistry.find("eta.llm.cost")
                .tag("operation", operation)
                .tag("model", model)
                .counter();
        return counter == null ? 0 : counter.count();
    }
}
