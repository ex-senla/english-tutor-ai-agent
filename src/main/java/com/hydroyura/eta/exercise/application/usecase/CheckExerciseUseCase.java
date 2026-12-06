package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseResult;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
public class CheckExerciseUseCase implements CheckExercise {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final CheckExerciseAttempt attempt;

    @Override
    public CheckExerciseResult execute(CheckExerciseCommand command) {
        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                return attempt.execute(command);
            } catch (OptimisticLockingFailureException e) {
                failure = e;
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
