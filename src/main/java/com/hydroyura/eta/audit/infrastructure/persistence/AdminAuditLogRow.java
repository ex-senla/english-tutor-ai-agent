package com.hydroyura.eta.audit.infrastructure.persistence;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import java.time.Instant;
import java.util.UUID;

/**
 * Конструкторная JPQL-проекция записи журнала аудита.
 */
public record AdminAuditLogRow(
        UUID id,
        UUID actorTeacherId,
        AdminAuditAction action,
        AdminAuditTargetType targetType,
        UUID targetId,
        Instant createdAt,
        String metadata) {
}
