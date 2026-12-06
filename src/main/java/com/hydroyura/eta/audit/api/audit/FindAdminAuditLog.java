package com.hydroyura.eta.audit.api.audit;

import java.util.List;

public interface FindAdminAuditLog {

    List<AdminAuditLogEntry> findAll();
}
