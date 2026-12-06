package com.hydroyura.eta.audit.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AdminAuditLogDataRepository extends JpaRepository<AdminAuditLogJpa, UUID> {

    @Query("""
            SELECT new com.hydroyura.eta.audit.infrastructure.persistence.AdminAuditLogRow(
                a.id, a.actorTeacherId, a.action, a.targetType, a.targetId, a.createdAt, a.metadata)
            FROM AdminAuditLogJpa a
            ORDER BY a.createdAt DESC, a.id
            """)
    List<AdminAuditLogRow> findAllOrdered();
}
