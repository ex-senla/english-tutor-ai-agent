package com.hydroyura.eta.exercise.application.port;

import java.util.Objects;

/**
 * Ответ LLM как текст. Пустая строка означает, что провайдер ответил без содержимого; разбор и
 * проверку текста выполняет application.
 */
public record LlmCompletion(String text) {

    public LlmCompletion {
        Objects.requireNonNull(text, "text must not be null");
    }
}
