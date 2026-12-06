package com.hydroyura.eta.shared.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class LlmCostPropertiesTest {

    @Test
    void shouldHaveSafeZeroDefaults() {
        var properties = new LlmCostProperties();

        assertThat(properties.getDefault().getInput()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(properties.getDefault().getOutput()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(properties.getModels()).isEmpty();
    }

    @Test
    void shouldBindDefaultAndPerModelPrices() {
        var source = new MapConfigurationPropertySource(Map.of(
                "eta.llm.cost.default.input", "10",
                "eta.llm.cost.default.output", "40",
                "eta.llm.cost.models.deepseek-chat.input", "5",
                "eta.llm.cost.models.deepseek-chat.output", "15"));

        var properties = new Binder(source).bindOrCreate("eta.llm.cost", LlmCostProperties.class);

        assertThat(properties.getDefault().getInput()).isEqualByComparingTo(new BigDecimal("10"));
        assertThat(properties.getDefault().getOutput()).isEqualByComparingTo(new BigDecimal("40"));
        assertThat(properties.getModels().get("deepseek-chat").getInput())
                .isEqualByComparingTo(new BigDecimal("5"));
        assertThat(properties.getModels().get("deepseek-chat").getOutput())
                .isEqualByComparingTo(new BigDecimal("15"));
    }
}
