package com.hydroyura.eta.audit.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditLogId;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.audit.domain.AdminAuditLog;
import com.hydroyura.eta.audit.domain.AdminAuditLogRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional
public class RecordAdminAuditUseCase implements RecordAdminAudit {

    private final AdminAuditLogRepository repository;

    @Override
    public void record(RecordAdminAuditCommand command) {
        var log = AdminAuditLog.record(
                AdminAuditLogId.generate(),
                command.actorTeacherId(),
                command.action(),
                command.targetType(),
                command.targetId(),
                Instant.now(),
                command.metadata());
        repository.save(log);
    }
}
