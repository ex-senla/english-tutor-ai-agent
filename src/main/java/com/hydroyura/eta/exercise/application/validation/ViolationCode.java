package com.hydroyura.eta.exercise.application.validation;

/**
 * Код нарушения детерминированной валидации результата генерации (issue #166, 10 проверок).
 *
 * <p>Перечень является источником истины для документа {@code docs/exercise-validation.md}
 * (программная сверка {@code ExerciseValidationDocsTest}) и метрик
 * {@code eta.llm.call.errors{reason=…}}: коды структуры ({@link #INVALID_RESPONSE},
 * {@link #EMPTY_ITEMS}) учитываются как {@code invalid_response}, остальные — как
 * {@code validation_failed}. Правило {@code POSITION_SKEW} намеренно отсутствует: позиция
 * правильного варианта MC выравнивается кодом (D24) и не отбраковывается.</p>
 */
public enum ViolationCode {

    /** Ответ LLM не разбирается по схеме типа (не JSON, корень не объект, {@code items} не массив). */
    INVALID_RESPONSE,
    /** Ответ не содержит ни одного пункта. */
    EMPTY_ITEMS,
    /** У пункта отсутствует обязательное поле (пустые sentence/answer, для MC — options). */
    MISSING_FIELD,
    /** Число пунктов не равно запрошенному. */
    WRONG_COUNT,
    /** Пункт не соответствует типу (Gap Fill с вариантами, MC не с 4 вариантами). */
    TYPE_MISMATCH,
    /** Число пропусков {@code ___} в предложении не равно одному. */
    BLANK_COUNT,
    /** Gap Fill: знаменательный ответ без подсказки-леммы {@code ___ (go)}. */
    HINT_MISSING,
    /** Подсказка-лемма запрещена (MC) или скобки вне подсказки (Gap Fill). */
    HINT_FORBIDDEN,
    /** Ответ недопустим по форме: более 4 слов, разделители {@code /} или {@code or}, скобки, {@code ___}. */
    ANSWER_INVALID,
    /** MC: правильный ответ не совпадает ровно с одним вариантом. */
    ANSWER_NOT_IN_OPTIONS,
    /** Предложения (или заполненные предложения) дублируются после нормализации. */
    DUPLICATE_SENTENCE,
    /** Один и тот же нормализованный ответ встречается чаще допустимого. */
    DUPLICATE_ANSWER,
    /** Предложение короче трёх знаменательных слов. */
    SENTENCE_TOO_SHORT,
    /** Предложение не оканчивается знаком {@code . ? !}. */
    SENTENCE_NO_PUNCTUATION,
    /** В предложении присутствует нелатиница (например, кириллица). */
    NON_ENGLISH,
    /** Правильный ответ совпал с запрещённой для темы формой ({@code answerMustNotMatch}). */
    TOPIC_MISMATCH,
    /** Число слов предложения превышает лимит уровня CEFR ученика. */
    LEVEL_TOO_COMPLEX,
    /** MC: варианты совпадают после нормализации или эквивалентны по стяжению. */
    AMBIGUOUS_OPTIONS
}
