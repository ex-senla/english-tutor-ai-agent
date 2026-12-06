package com.hydroyura.eta.chatbot.application.ratelimit;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Конфигурация лимитов LLM-вызовов на учителя.
 *
 * <p>{@code eta.llm.rate-limit.*}: лимиты групп {@code generate}/{@code translate}/{@code validate},
 * глобальный потолок {@code global} и длительность скользящего окна {@code window}.</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "eta.llm.rate-limit")
public class LlmRateLimitProperties {

    private int generate = 50;

    private int translate = 300;

    private int validate = 30;

    private int global = 5000;

    private Duration window = Duration.ofHours(24);
}
