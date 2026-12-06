package com.hydroyura.eta.audit.domain;

import com.hydroyura.eta.audit.api.audit.AdminAuditLogEntry;
import java.util.List;

public interface AdminAuditLogRepository {

    AdminAuditLog save(AdminAuditLog log);

    List<AdminAuditLogEntry> findAll();
}
