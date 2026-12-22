package com.hydroyura.eta.exercise.application.port;

import java.util.Objects;

/**
 * Готовый запрос к LLM: тексты системного и пользовательского сообщений. Сборка запроса — в
 * application ({@code PromptAssembler}); адаптер порта ничего не знает о каталоге, типах и тарифах.
 */
public record LlmRequest(String systemPrompt, String userPrompt) {

    public LlmRequest {
        Objects.requireNonNull(systemPrompt, "systemPrompt must not be null");
        Objects.requireNonNull(userPrompt, "userPrompt must not be null");
    }
}
