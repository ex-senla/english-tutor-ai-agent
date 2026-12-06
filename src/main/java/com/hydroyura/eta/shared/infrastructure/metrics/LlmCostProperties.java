package com.hydroyura.eta.shared.infrastructure.metrics;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Цены LLM-вызовов в рублях за 1M токенов.
 *
 * <p>Структура: {@code eta.llm.cost.default.input/output} — цена по умолчанию,
 * {@code eta.llm.cost.models.<model>.input/output} — цена конкретной модели.
 * Значения по умолчанию — 0 (безопасный ноль): стоимость не считается, пока цены не заданы
 * эксплуатацией через env/yaml.</p>
 */
@ConfigurationProperties(prefix = "eta.llm.cost")
public class LlmCostProperties {

    private ModelPrice defaultPrice = new ModelPrice();

    private Map<String, ModelPrice> models = new HashMap<>();

    public ModelPrice getDefault() {
        return defaultPrice;
    }

    public void setDefault(ModelPrice defaultPrice) {
        this.defaultPrice = defaultPrice;
    }

    public Map<String, ModelPrice> getModels() {
        return models;
    }

    public void setModels(Map<String, ModelPrice> models) {
        this.models = models;
    }

    /**
     * Цена одной модели за 1M токенов.
     */
    public static class ModelPrice {

        private BigDecimal input = BigDecimal.ZERO;

        private BigDecimal output = BigDecimal.ZERO;

        public BigDecimal getInput() {
            return input;
        }

        public void setInput(BigDecimal input) {
            this.input = input;
        }

        public BigDecimal getOutput() {
            return output;
        }

        public void setOutput(BigDecimal output) {
            this.output = output;
        }
    }
}
