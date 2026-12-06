package com.hydroyura.eta.support.api.support;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Контракт доменной ошибки: попытка записи сообщения в тред поддержки, статус которого
 * отличен от {@code OPEN} (например, {@code CLOSED}). Находится в {@code support.api.support},
 * чтобы быть доступным другим модулям через named interface {@code support} без нарушения
 * границ Modulith. Механизм закрытия тредов — отдельная задача (issue #83).
 */
public class SupportThreadClosedException extends DomainException {

    public SupportThreadClosedException(SupportThreadId threadId) {
        super("Support thread is closed: " + threadId);
    }
}
