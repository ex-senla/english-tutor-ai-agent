package com.hydroyura.eta.audit.api.audit;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.UUID;

/**
 * Read-проекция записи журнала аудита для {@link FindAdminAuditLog}.
 */
public record AdminAuditLogEntry(
        AdminAuditLogId id,
        TeacherId actorTeacherId,
        AdminAuditAction action,
        AdminAuditTargetType targetType,
        UUID targetId,
        Instant createdAt,
        String metadata) {
}
