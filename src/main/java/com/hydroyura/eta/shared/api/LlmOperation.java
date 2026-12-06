package com.hydroyura.eta.shared.api;

import java.util.Locale;

/**
 * Прикладные LLM-операции, измеряемые таймером {@code eta.llm.call}.
 *
 * <p>Значение {@link #tagValue()} — экспортируемый тег {@code operation} в lower_snake;
 * единая лексика исключает расползание строковых литералов между адаптерами модулей
 * exercise и dictionary.</p>
 */
public enum LlmOperation {

    GENERATE_EXERCISE,
    VALIDATE_TOPIC,
    TRANSLATE_WORD,
    SUGGEST_POS_TRANSLATIONS;

    public String tagValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
