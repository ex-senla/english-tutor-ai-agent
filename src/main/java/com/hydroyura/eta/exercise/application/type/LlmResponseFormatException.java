package com.hydroyura.eta.exercise.application.type;

/**
 * Текст ответа LLM нельзя разобрать по схеме типа упражнения (не JSON, нет {@code items}, поле не
 * той формы). Внутренняя ошибка application: {@code ExerciseDraftService} превращает её в
 * контролируемую {@code ExerciseGenerationException} и метрику {@code reason=invalid_response}.
 */
public class LlmResponseFormatException extends RuntimeException {

    public LlmResponseFormatException(String message) {
        super(message);
    }

    public LlmResponseFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
