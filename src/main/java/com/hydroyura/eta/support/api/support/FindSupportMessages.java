package com.hydroyura.eta.support.api.support;

public interface FindSupportMessages {

    int MAX_HISTORY_SIZE = 20;

    SupportThreadHistory findByThreadId(SupportThreadId threadId, int limit);
}
