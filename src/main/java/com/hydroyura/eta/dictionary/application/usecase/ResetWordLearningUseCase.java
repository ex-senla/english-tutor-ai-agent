package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.ResetWordLearning;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
@Slf4j
public class ResetWordLearningUseCase implements ResetWordLearning {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final ResetWordLearningAttempt attempt;

    @Override
    public void execute(DictionaryId dictionaryId, WordInfoId wordInfoId) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(wordInfoId, "wordInfoId must not be null");

        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                attempt.execute(dictionaryId, wordInfoId);
                log.info("Learning reset for word {} in dictionary {}", wordInfoId, dictionaryId);
                return;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict resetting word {} in dictionary {}, attempt {}/{}",
                        wordInfoId, dictionaryId, attemptNumber, MAX_ATTEMPTS, e);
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
