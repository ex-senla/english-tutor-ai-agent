package com.hydroyura.eta.audit.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditLogEntry;
import com.hydroyura.eta.audit.api.audit.FindAdminAuditLog;
import com.hydroyura.eta.audit.domain.AdminAuditLogRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FindAdminAuditLogUseCase implements FindAdminAuditLog {

    private final AdminAuditLogRepository repository;

    @Override
    public List<AdminAuditLogEntry> findAll() {
        return repository.findAll();
    }
}
