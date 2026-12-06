package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
import com.hydroyura.eta.exercise.domain.interactive.TokenHasher;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@Slf4j
public class OpenInteractiveExerciseUseCase implements OpenInteractiveExercise {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final OpenInteractiveExerciseAttempt attempt;

    private final TokenHasher tokenHasher;

    public OpenInteractiveExerciseUseCase(OpenInteractiveExerciseAttempt attempt, TokenHasher tokenHasher) {
        this.attempt = Objects.requireNonNull(attempt, "attempt must not be null");
        this.tokenHasher = Objects.requireNonNull(tokenHasher, "tokenHasher must not be null");
    }

    @Override
    public Optional<ExerciseSolvePageModel> open(String token) {
        Objects.requireNonNull(token, "token must not be null");
        var tokenHash = tokenHasher.hash(token);

        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                return attempt.attempt(token, tokenHash);
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict opening interactive exercise, attempt {}/{}",
                        attemptNumber, MAX_ATTEMPTS, e);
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
