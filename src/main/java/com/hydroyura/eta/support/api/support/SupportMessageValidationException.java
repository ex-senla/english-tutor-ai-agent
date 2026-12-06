package com.hydroyura.eta.support.api.support;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение валидации добавляемого сообщения поддержки: текст blank либо длиннее
 * {@link AppendSupportMessage#MAX_MESSAGE_TEXT_LENGTH}. Находится в {@code support.api.support},
 * чтобы быть доступным другим модулям через named interface {@code support}.
 *
 * <p>В сообщение исключения кладётся только краткое описание причины, но не сам текст.</p>
 */
public class SupportMessageValidationException extends DomainException {

    public SupportMessageValidationException(String reason) {
        super("Support message validation failed: " + reason);
    }
}
