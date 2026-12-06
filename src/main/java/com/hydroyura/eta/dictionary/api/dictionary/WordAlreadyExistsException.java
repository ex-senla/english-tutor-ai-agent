package com.hydroyura.eta.dictionary.api.dictionary;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Узкое доменное исключение: слово уже существует в словаре (по значению, без учёта регистра).
 * Находится в {@code dictionary.api.dictionary}, чтобы быть доступным модулю chatbot (ловит)
 * без нарушения границ Modulith (named interface {@code dictionary}).
 */
public class WordAlreadyExistsException extends DomainException {

    public WordAlreadyExistsException(String value) {
        super("Word already exists in dictionary: " + value);
    }
}
