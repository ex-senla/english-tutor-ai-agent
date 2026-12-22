package com.hydroyura.eta.exercise.application.port;

/**
 * Исходящий порт вызова LLM для генерации упражнения: готовые сообщения → текст ответа.
 *
 * <p>Контракт узкий намеренно: порт не знает о теме, типе, доступе и формате ответа, поэтому
 * провайдера можно заменить, а вся логика (сборка запроса, разбор, проверка) тестируется без
 * мока клиента LLM.</p>
 */
public interface ExerciseLlmClient {

    /**
     * Выполняет один вызов LLM.
     *
     * @throws com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException если вызов не удался
     *                                                                             (сеть, таймаут, ошибка провайдера);
     *                                                                             причина сохраняется как {@code cause}
     */
    LlmCompletion complete(LlmRequest request);
}
