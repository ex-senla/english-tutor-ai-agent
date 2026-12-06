package com.hydroyura.eta.support.api.support;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: тред поддержки с указанным идентификатором не найден. Находится в
 * {@code support.api.support}, чтобы быть доступным другим модулям через named interface
 * {@code support} без нарушения границ Modulith.
 */
public class SupportThreadNotFoundException extends DomainException {

    public SupportThreadNotFoundException(SupportThreadId threadId) {
        super("Support thread not found: " + threadId);
    }
}
