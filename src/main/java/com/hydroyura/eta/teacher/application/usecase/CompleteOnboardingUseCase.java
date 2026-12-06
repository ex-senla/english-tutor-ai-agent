package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.teacher.api.teacher.CompleteOnboarding;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
public class CompleteOnboardingUseCase implements CompleteOnboarding {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final CompleteOnboardingAttempt attempt;

    @Override
    public void execute(TeacherId teacherId) {
        Objects.requireNonNull(teacherId, "TeacherId must not be null");

        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                attempt.execute(teacherId);
                return;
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
