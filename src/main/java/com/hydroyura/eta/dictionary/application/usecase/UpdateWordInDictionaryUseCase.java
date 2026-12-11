package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
@Slf4j
public class UpdateWordInDictionaryUseCase implements UpdateWordInDictionary {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final UpdateWordInDictionaryAttempt attempt;

    @Override
    public void execute(UpdateWordCommand cmd) {
        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                attempt.execute(cmd);
                log.info("Word '{}' updated in dictionary {}", cmd.value(), cmd.dictionaryId());
                return;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict updating word in dictionary {}, attempt {}/{}",
                        cmd.dictionaryId(), attemptNumber, MAX_ATTEMPTS, e);
                if (attemptNumber < MAX_ATTEMPTS) {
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
