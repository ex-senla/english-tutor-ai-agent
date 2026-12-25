package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.RecordWordReview;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
@Slf4j
public class RecordWordReviewUseCase implements RecordWordReview {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final RecordWordReviewAttempt attempt;

    @Override
    public void execute(DictionaryId dictionaryId, Set<WordInfoId> correctWordIds,
            Set<WordInfoId> incorrectWordIds) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(correctWordIds, "correctWordIds must not be null");
        Objects.requireNonNull(incorrectWordIds, "incorrectWordIds must not be null");

        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                attempt.execute(dictionaryId, correctWordIds, incorrectWordIds);
                log.info("Recorded review results for dictionary {}: correct={}, incorrect={}",
                        dictionaryId, correctWordIds.size(), incorrectWordIds.size());
                return;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict recording review results in dictionary {}, attempt {}/{}",
                        dictionaryId, attemptNumber, MAX_ATTEMPTS, e);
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
