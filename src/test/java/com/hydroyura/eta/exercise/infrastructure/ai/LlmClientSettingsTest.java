package com.hydroyura.eta.exercise.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/**
 * T-P4-06 / V-7 / F1: значения таймаута и транспортного retry клиента LLM заданы явно в
 * {@code application.yaml} (без Spring-контекста): {@code spring.ai.openai.timeout}=60 s (call-timeout одной
 * HTTP-попытки), {@code spring.ai.openai.max-retries}=0 (транспортный retry SDK отключён — «транспорт не
 * повторяем», D8; дефолт Spring AI = 3 скрыто множил бы запросы). Env-переопределения
 * {@code ETA_LLM_TIMEOUT}/{@code ETA_LLM_MAX_RETRIES} работают; отсутствие свойств (откат на дефолт
 * библиотеки) ломает тест.
 */
class LlmClientSettingsTest {

    @Test
    void applicationYamlShouldConfigureTimeoutAndMaxRetries() throws java.io.IOException {
        var environment = environment(Map.of());

        assertThat(environment.getProperty("spring.ai.openai.timeout"))
                .as("spring.ai.openai.timeout must be set explicitly").isNotNull();
        assertThat(environment.getProperty("spring.ai.openai.max-retries"))
                .as("spring.ai.openai.max-retries must be set explicitly").isNotNull();

        assertThat(timeout(environment)).isEqualTo(Duration.ofSeconds(60));
        assertThat(maxRetries(environment)).isZero();
    }

    @Test
    void envOverridesShouldWin() throws java.io.IOException {
        var environment = environment(Map.of("ETA_LLM_TIMEOUT", "30s", "ETA_LLM_MAX_RETRIES", "1"));

        assertThat(timeout(environment)).isEqualTo(Duration.ofSeconds(30));
        assertThat(maxRetries(environment)).isEqualTo(1);
    }

    @Test
    void maxRetriesShouldNotExceedUpperBound() throws java.io.IOException {
        // D8: транспортный retry ≤ 2 как верхняя граница; MVP = 0 (пересчёт формулы наихудшего ожидания)
        assertThat(maxRetries(environment(Map.of()))).isLessThanOrEqualTo(2);
    }

    private static StandardEnvironment environment(Map<String, String> overrides) throws java.io.IOException {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        var sources = new YamlPropertySourceLoader().load("application.yaml",
                new ClassPathResource("application.yaml"));
        sources.forEach(environment.getPropertySources()::addLast);
        if (!overrides.isEmpty()) {
            environment.getPropertySources().addFirst(
                    new MapPropertySource("overrides", new java.util.HashMap<String, Object>(overrides)));
        }
        return environment;
    }

    private static Duration timeout(StandardEnvironment environment) {
        var resolved = environment.resolvePlaceholders(environment.getProperty("spring.ai.openai.timeout"));
        return new Binder(new MapConfigurationPropertySource(Map.of("spring.ai.openai.timeout", resolved)))
                .bind("spring.ai.openai.timeout", Duration.class).get();
    }

    private static Integer maxRetries(StandardEnvironment environment) {
        var resolved = environment.resolvePlaceholders(environment.getProperty("spring.ai.openai.max-retries"));
        return Integer.valueOf(resolved);
    }
}
