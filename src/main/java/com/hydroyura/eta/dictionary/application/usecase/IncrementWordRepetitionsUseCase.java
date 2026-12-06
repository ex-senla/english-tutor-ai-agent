package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
@Slf4j
public class IncrementWordRepetitionsUseCase implements IncrementWordRepetitions {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final IncrementWordRepetitionsAttempt attempt;

    @Override
    public void execute(DictionaryId dictionaryId, Set<WordInfoId> wordInfoIds) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(wordInfoIds, "wordInfoIds must not be null");

        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                attempt.execute(dictionaryId, wordInfoIds);
                log.info("Incremented repetitions for {} words in dictionary {}",
                        wordInfoIds.size(), dictionaryId);
                return;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict incrementing repetitions in dictionary {}, attempt {}/{}",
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
