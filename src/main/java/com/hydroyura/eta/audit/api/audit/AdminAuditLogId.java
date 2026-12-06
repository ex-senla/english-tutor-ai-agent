package com.hydroyura.eta.audit.api.audit;

import java.util.Objects;
import java.util.UUID;

public record AdminAuditLogId(UUID value) {

    public AdminAuditLogId {
        Objects.requireNonNull(value, "AdminAuditLogId must not be null");
    }

    public static AdminAuditLogId generate() {
        return new AdminAuditLogId(UUID.randomUUID());
    }
}
