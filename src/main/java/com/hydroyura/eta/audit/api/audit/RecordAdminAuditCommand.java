package com.hydroyura.eta.audit.api.audit;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Objects;
import java.util.UUID;

public record RecordAdminAuditCommand(
        TeacherId actorTeacherId,
        AdminAuditAction action,
        AdminAuditTargetType targetType,
        UUID targetId,
        String metadata) {

    public RecordAdminAuditCommand {
        Objects.requireNonNull(actorTeacherId, "actorTeacherId must not be null");
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(targetType, "targetType must not be null");
        Objects.requireNonNull(targetId, "targetId must not be null");
    }
}
