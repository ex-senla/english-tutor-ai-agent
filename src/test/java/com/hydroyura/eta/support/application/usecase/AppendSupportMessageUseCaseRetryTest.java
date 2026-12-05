package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.AppendSupportMessageCommand;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AppendSupportMessageUseCaseRetryTest {

    private final AppendSupportMessageAttempt attempt = mock(AppendSupportMessageAttempt.class);

    private final SupportThreadId threadId = SupportThreadId.generate();

    private AppendSupportMessageCommand command() {
        return new AppendSupportMessageCommand(threadId, SupportAuthor.TEACHER, "hello");
    }

    @Test
    void shouldRecoverAfterOptimisticLockConflict() {
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).append(threadId, SupportAuthor.TEACHER, "hello");

        new AppendSupportMessageUseCase(attempt).append(command());

        verify(attempt, times(2)).append(threadId, SupportAuthor.TEACHER, "hello");
    }

    @Test
    void shouldRethrowOriginalExceptionWhenAttemptsExhausted() {
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).append(threadId, SupportAuthor.TEACHER, "hello");

        var useCase = new AppendSupportMessageUseCase(attempt);

        assertThatThrownBy(() -> useCase.append(command()))
                .isSameAs(failure);

        verify(attempt, times(3)).append(threadId, SupportAuthor.TEACHER, "hello");
    }

    @Test
    void shouldNotRetryNonOptimisticLockingFailure() {
        doThrow(new IllegalArgumentException("Support thread not found: " + threadId))
                .when(attempt).append(threadId, SupportAuthor.TEACHER, "hello");

        var useCase = new AppendSupportMessageUseCase(attempt);

        assertThatThrownBy(() -> useCase.append(command()))
                .isInstanceOf(IllegalArgumentException.class);

        verify(attempt, times(1)).append(threadId, SupportAuthor.TEACHER, "hello");
    }
}
