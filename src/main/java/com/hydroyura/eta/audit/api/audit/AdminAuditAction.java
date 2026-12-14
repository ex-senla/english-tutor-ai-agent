package com.hydroyura.eta.audit.api.audit;

public enum AdminAuditAction {

    /**
     * Legacy (#149): только чтение исторических записей, новые не создаются.
     */
    IMPERSONATION_START,

    /**
     * Legacy (#149): только чтение исторических записей, новые не создаются.
     */
    IMPERSONATION_END,

    SUPPORT_THREAD_CLOSE,

    SUPPORT_THREAD_REPLY;
}
