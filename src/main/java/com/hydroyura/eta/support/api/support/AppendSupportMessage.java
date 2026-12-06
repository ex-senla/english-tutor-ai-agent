package com.hydroyura.eta.support.api.support;

public interface AppendSupportMessage {

    int MAX_MESSAGE_TEXT_LENGTH = 4096;

    void append(AppendSupportMessageCommand command);
}
