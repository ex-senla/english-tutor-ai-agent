package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.support.api.support.SupportAuthor;
import java.time.Instant;

/**
 * Конструкторная JPQL-проекция сообщения треда поддержки.
 */
public record SupportMessageRow(SupportAuthor author, String text, Instant createdAt) {
}
