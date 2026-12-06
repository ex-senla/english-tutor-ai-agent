package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.student.ChangeStudentLevel;
import com.hydroyura.eta.student.api.student.ChangeStudentLevelCommand;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@RequiredArgsConstructor
@Slf4j
public class ChangeStudentLevelUseCase implements ChangeStudentLevel {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final ChangeStudentLevelAttempt attempt;

    @Override
    public void execute(ChangeStudentLevelCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(command.studentId(), "studentId must not be null");
        Objects.requireNonNull(command.level(), "level must not be null");

        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                attempt.execute(command);
                log.info("Student '{}' level changed to {}", command.studentId(), command.level());
                return;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict changing level of student {}, attempt {}/{}",
                        command.studentId(), attemptNumber, MAX_ATTEMPTS, e);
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
