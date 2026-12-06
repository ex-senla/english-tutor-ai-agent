package com.hydroyura.eta.audit.application.config;

import com.hydroyura.eta.audit.api.audit.FindAdminAuditLog;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.application.usecase.FindAdminAuditLogUseCase;
import com.hydroyura.eta.audit.application.usecase.RecordAdminAuditUseCase;
import com.hydroyura.eta.audit.domain.AdminAuditLogRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AuditConfig {

    @Bean
    RecordAdminAudit recordAdminAudit(AdminAuditLogRepository repository) {
        return new RecordAdminAuditUseCase(repository);
    }

    @Bean
    FindAdminAuditLog findAdminAuditLog(AdminAuditLogRepository repository) {
        return new FindAdminAuditLogUseCase(repository);
    }
}
