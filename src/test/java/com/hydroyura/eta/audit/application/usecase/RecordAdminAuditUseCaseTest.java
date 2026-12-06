package com.hydroyura.eta.audit.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.audit.domain.AdminAuditLog;
import com.hydroyura.eta.audit.domain.AdminAuditLogRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RecordAdminAuditUseCaseTest {

    private final AdminAuditLogRepository repository = mock(AdminAuditLogRepository.class);

    @Test
    void recordShouldSaveGeneratedAggregate() {
        var actor = TeacherId.generate();
        var targetId = UUID.randomUUID();
        var command = new RecordAdminAuditCommand(actor, AdminAuditAction.SUPPORT_THREAD_CLOSE,
                AdminAuditTargetType.SUPPORT_THREAD, targetId, null);

        new RecordAdminAuditUseCase(repository).record(command);

        var captor = ArgumentCaptor.forClass(AdminAuditLog.class);
        verify(repository).save(captor.capture());

        var log = captor.getValue();
        assertThat(log.getId()).isNotNull();
        assertThat(log.getActorTeacherId()).isEqualTo(actor);
        assertThat(log.getAction()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_CLOSE);
        assertThat(log.getTargetType()).isEqualTo(AdminAuditTargetType.SUPPORT_THREAD);
        assertThat(log.getTargetId()).isEqualTo(targetId);
        assertThat(log.getCreatedAt()).isNotNull();
        assertThat(log.getMetadata()).isNull();
    }
}
