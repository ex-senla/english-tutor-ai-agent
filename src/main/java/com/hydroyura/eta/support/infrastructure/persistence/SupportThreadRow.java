package com.hydroyura.eta.support.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

/**
 * Конструкторная JPQL-проекция summary-полей треда поддержки (без сообщений).
 */
public record SupportThreadRow(UUID id, UUID teacherId, Instant createdAt, Instant lastMessageAt) {
}
