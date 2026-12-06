package com.hydroyura.eta.audit.domain;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditLogId;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Association;
import org.jmolecules.ddd.annotation.Identity;

/**
 * Append-only запись журнала аудита чувствительных write-действий администратора.
 *
 * <p>Неизменяемый агрегат без мутирующих методов: {@code metadata} в v1 всегда {@code null},
 * колонка зарезервирована для будущей семантики.</p>
 */
@Getter
@AggregateRoot
public final class AdminAuditLog {

    @Identity
    private final AdminAuditLogId id;

    @Association
    private final TeacherId actorTeacherId;

    private final AdminAuditAction action;

    private final AdminAuditTargetType targetType;

    private final UUID targetId;

    private final Instant createdAt;

    private final String metadata;

    private AdminAuditLog(AdminAuditLogId id, TeacherId actorTeacherId, AdminAuditAction action,
            AdminAuditTargetType targetType, UUID targetId, Instant createdAt, String metadata) {
        this.id = id;
        this.actorTeacherId = actorTeacherId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.createdAt = createdAt;
        this.metadata = metadata;
    }

    public static AdminAuditLog record(AdminAuditLogId id, TeacherId actorTeacherId, AdminAuditAction action,
            AdminAuditTargetType targetType, UUID targetId, Instant createdAt, String metadata) {
        Objects.requireNonNull(id, "AdminAuditLogId must not be null");
        Objects.requireNonNull(actorTeacherId, "TeacherId must not be null");
        Objects.requireNonNull(action, "AdminAuditAction must not be null");
        Objects.requireNonNull(targetType, "AdminAuditTargetType must not be null");
        Objects.requireNonNull(targetId, "targetId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        return new AdminAuditLog(id, actorTeacherId, action, targetType, targetId, createdAt, metadata);
    }
}
