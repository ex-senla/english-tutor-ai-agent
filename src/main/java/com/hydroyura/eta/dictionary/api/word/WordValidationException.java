package com.hydroyura.eta.dictionary.api.word;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Узкое доменное исключение: значение слова не прошло валидацию словаря. Находится в
 * {@code dictionary.api.word}, чтобы быть доступным модулю chatbot (ловит) без нарушения
 * границ Modulith (named interface {@code word}).
 */
public class WordValidationException extends DomainException {

    public WordValidationException(String value) {
        super("Word validation failed: " + value);
    }
}
