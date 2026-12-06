package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.support.api.support.SupportAuthor;
import java.time.Instant;
import java.util.UUID;

/**
 * Конструкторная JPQL-проекция сообщения треда поддержки.
 */
public record SupportMessageRow(UUID id, SupportAuthor author, String text, Instant createdAt) {
}
