package com.hydroyura.eta.shared.infrastructure.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Сборка инфраструктуры учёта стоимости LLM в модуле shared.
 */
@Configuration
@EnableConfigurationProperties(LlmCostProperties.class)
public class SharedLlmMetricsConfig {

    @Bean
    public LlmUsageRecorder llmUsageRecorder(MeterRegistry meterRegistry,
            LlmCostProperties costProperties,
            @Value("${spring.ai.openai.chat.model:unknown}") String fallbackModel) {
        return new LlmUsageRecorder(meterRegistry, costProperties, fallbackModel);
    }
}
