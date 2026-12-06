package com.hydroyura.eta.shared.api;

/**
 * Framework-free DTO с извлечёнными из ответа LLM данными о расходе токенов и модели.
 *
 * <p>Создаётся адаптерами Spring AI из {@code ChatResponseMetadata}: {@code inputTokens} —
 * prompt-токены, {@code outputTokens} — completion-токены, {@code model} — имя модели ответа
 * (может отсутствовать). Любое из полей может быть {@code null}; интерпретация null-значений —
 * забота {@code LlmUsageRecorder}.</p>
 *
 * @param inputTokens  число токенов запроса (prompt), может быть {@code null}
 * @param outputTokens число токенов ответа (completion), может быть {@code null}
 * @param model        имя модели из метаданных ответа, может быть {@code null}
 */
public record LlmUsage(Integer inputTokens, Integer outputTokens, String model) {
}
