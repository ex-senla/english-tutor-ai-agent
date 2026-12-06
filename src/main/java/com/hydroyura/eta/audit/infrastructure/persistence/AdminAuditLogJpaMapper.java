package com.hydroyura.eta.audit.infrastructure.persistence;

import com.hydroyura.eta.audit.api.audit.AdminAuditLogEntry;
import com.hydroyura.eta.audit.api.audit.AdminAuditLogId;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;

final class AdminAuditLogJpaMapper {

    AdminAuditLogJpa toEntity(com.hydroyura.eta.audit.domain.AdminAuditLog domain) {
        var entity = new AdminAuditLogJpa();
        entity.id = domain.getId().value();
        entity.actorTeacherId = domain.getActorTeacherId().value();
        entity.action = domain.getAction();
        entity.targetType = domain.getTargetType();
        entity.targetId = domain.getTargetId();
        entity.createdAt = domain.getCreatedAt();
        entity.metadata = domain.getMetadata();
        return entity;
    }

    AdminAuditLogEntry toEntry(AdminAuditLogRow row) {
        return new AdminAuditLogEntry(
                new AdminAuditLogId(row.id()),
                new TeacherId(row.actorTeacherId()),
                row.action(),
                row.targetType(),
                row.targetId(),
                row.createdAt(),
                row.metadata());
    }
}
