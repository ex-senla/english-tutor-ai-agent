package com.hydroyura.eta.audit.infrastructure.persistence;

import com.hydroyura.eta.audit.api.audit.AdminAuditLogEntry;
import com.hydroyura.eta.audit.domain.AdminAuditLog;
import com.hydroyura.eta.audit.domain.AdminAuditLogRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaAdminAuditLogRepository implements AdminAuditLogRepository {

    private final AdminAuditLogDataRepository dataRepository;

    private final AdminAuditLogJpaMapper mapper = new AdminAuditLogJpaMapper();

    private final EntityManager entityManager;

    public JpaAdminAuditLogRepository(AdminAuditLogDataRepository dataRepository, EntityManager entityManager) {
        this.dataRepository = dataRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public AdminAuditLog save(AdminAuditLog log) {
        entityManager.persist(mapper.toEntity(log));
        return log;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminAuditLogEntry> findAll() {
        return dataRepository.findAllOrdered().stream()
                .map(mapper::toEntry)
                .toList();
    }
}
