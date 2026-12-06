package com.hydroyura.eta.support.api.support;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;

/**
 * Команда добавления сообщения в тред поддержки.
 *
 * <p>{@code actorTeacherId} — реальный администратор текущего чата, заполняется только для
 * {@link SupportAuthor#ADMIN}; для учительского пути ({@code TEACHER}) всегда {@code null}.</p>
 */
public record AppendSupportMessageCommand(
        SupportThreadId threadId,
        SupportAuthor author,
        String text,
        TeacherId actorTeacherId) {
}
