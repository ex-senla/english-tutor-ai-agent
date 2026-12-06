package com.hydroyura.eta.support.api.support;

import java.util.List;
import java.util.Objects;

/**
 * Результат чтения истории диалога поддержки: выбранные сообщения и флаг обрезки.
 *
 * <p>{@code truncated = true} означает, что в диалоге больше сообщений, чем выбрано;
 * флаг вычисляется исключительно репозиторием (чтение {@code limit + 1} строк без COUNT),
 * презентация не должна инферировать его из {@code messages.size() == limit}.</p>
 */
public record SupportThreadHistory(List<SupportMessageInfo> messages, boolean truncated) {

    public SupportThreadHistory {
        Objects.requireNonNull(messages, "messages must not be null");
        messages = List.copyOf(messages);
    }
}
