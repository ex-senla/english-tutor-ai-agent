package com.hydroyura.eta.audit.domain;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditLogId;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAuditLogTest {

    private final AdminAuditLogId id = AdminAuditLogId.generate();

    private final TeacherId actor = TeacherId.generate();

    private final UUID targetId = UUID.randomUUID();

    private final Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void recordShouldFillAllRequiredFields() {
        var log = AdminAuditLog.record(id, actor, AdminAuditAction.IMPERSONATION_START,
                AdminAuditTargetType.TEACHER, targetId, createdAt, null);

        assertThat(log.getId()).isEqualTo(id);
        assertThat(log.getActorTeacherId()).isEqualTo(actor);
        assertThat(log.getAction()).isEqualTo(AdminAuditAction.IMPERSONATION_START);
        assertThat(log.getTargetType()).isEqualTo(AdminAuditTargetType.TEACHER);
        assertThat(log.getTargetId()).isEqualTo(targetId);
        assertThat(log.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void recordShouldAllowNullableMetadata() {
        var log = AdminAuditLog.record(id, actor, AdminAuditAction.SUPPORT_THREAD_REPLY,
                AdminAuditTargetType.SUPPORT_THREAD, targetId, createdAt, null);

        assertThat(log.getMetadata()).isNull();
    }
}
