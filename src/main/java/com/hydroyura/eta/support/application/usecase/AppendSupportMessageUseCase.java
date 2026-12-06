package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.AppendSupportMessageCommand;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
@Slf4j
public class AppendSupportMessageUseCase implements AppendSupportMessage {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final AppendSupportMessageAttempt appendSupportMessageAttempt;

    @Override
    public void append(AppendSupportMessageCommand command) {
        var threadId = Objects.requireNonNull(command.threadId(), "threadId must not be null");
        var author = Objects.requireNonNull(command.author(), "author must not be null");
        var text = Objects.requireNonNull(command.text(), "text must not be null");

        OptimisticLockingFailureException failure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                appendSupportMessageAttempt.append(threadId, author, text, command.actorTeacherId());
                log.info("Support message appended to thread {} by {}", threadId.value(), author);
                return;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict appending message to thread {}, attempt {}/{}",
                        threadId.value(), attempt, MAX_ATTEMPTS, e);
                if (attempt < MAX_ATTEMPTS) {
                    sleepBeforeRetry();
                }
            }
        }
        throw failure;
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(RETRY_BACKOFF_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
