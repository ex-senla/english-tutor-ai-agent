package com.hydroyura.eta.exercise.application.config.properties;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Глобальные параметры интерактивного упражнения ({@code eta.exercise.interactive.*}).
 *
 * <p>Значения читаются в момент операции (глобальная конфигурация, не снимок на публикацию),
 * поэтому параметры однородны для всех ссылок. Все значения переопределяются env-переменными
 * {@code ETA_EXERCISE_INTERACTIVE_*}.</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "eta.exercise.interactive")
public class InteractiveExerciseProperties {

    private int attempts = 2;

    private int passThresholdPercent = 60;

    private Duration timeLimit = Duration.ofMinutes(30);

    private Duration ttl = Duration.ofDays(7);

    private String baseUrl = "http://localhost:8080";
}
