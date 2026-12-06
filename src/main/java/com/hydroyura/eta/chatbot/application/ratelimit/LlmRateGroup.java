package com.hydroyura.eta.chatbot.application.ratelimit;

import com.hydroyura.eta.shared.api.LlmOperation;

/**
 * Группа LLM-операций для rate limiting (по числу вызовов на учителя).
 *
 * <p>Соответствие операций лексики {@link LlmOperation} задаётся методом {@link #from(LlmOperation)}:
 * генерация упражнения — {@code GENERATE}, перевод слова и one-shot POS+переводы — {@code TRANSLATE},
 * валидация «своей темы» — {@code VALIDATE}.</p>
 */
public enum LlmRateGroup {

    GENERATE,
    TRANSLATE,
    VALIDATE;

    public static LlmRateGroup from(LlmOperation operation) {
        return switch (operation) {
            case GENERATE_EXERCISE -> GENERATE;
            case TRANSLATE_WORD, SUGGEST_POS_TRANSLATIONS -> TRANSLATE;
            case VALIDATE_TOPIC -> VALIDATE;
        };
    }
}
