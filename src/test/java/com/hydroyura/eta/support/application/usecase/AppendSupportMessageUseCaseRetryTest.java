package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.AppendSupportMessageCommand;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageValidationException;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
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
        return new AppendSupportMessageCommand(threadId, SupportAuthor.TEACHER, "hello", null);
    }

    @Test
    void shouldRecoverAfterOptimisticLockConflict() {
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).append(threadId, SupportAuthor.TEACHER, "hello", null);

        new AppendSupportMessageUseCase(attempt).append(command());

        verify(attempt, times(2)).append(threadId, SupportAuthor.TEACHER, "hello", null);
    }

    @Test
    void shouldRethrowOriginalExceptionWhenAttemptsExhausted() {
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).append(threadId, SupportAuthor.TEACHER, "hello", null);

        var useCase = new AppendSupportMessageUseCase(attempt);

        assertThatThrownBy(() -> useCase.append(command()))
                .isSameAs(failure);

        verify(attempt, times(3)).append(threadId, SupportAuthor.TEACHER, "hello", null);
    }

    @Test
    void shouldNotRetryNonOptimisticLockingFailure() {
        doThrow(new SupportThreadNotFoundException(threadId))
                .when(attempt).append(threadId, SupportAuthor.TEACHER, "hello", null);

        var useCase = new AppendSupportMessageUseCase(attempt);

        assertThatThrownBy(() -> useCase.append(command()))
                .isInstanceOf(SupportThreadNotFoundException.class);

        verify(attempt, times(1)).append(threadId, SupportAuthor.TEACHER, "hello", null);
    }

    @Test
    void shouldNotRetryValidationFailure() {
        doThrow(new SupportMessageValidationException("blank"))
                .when(attempt).append(threadId, SupportAuthor.TEACHER, "hello", null);

        var useCase = new AppendSupportMessageUseCase(attempt);

        assertThatThrownBy(() -> useCase.append(command()))
                .isInstanceOf(SupportMessageValidationException.class);

        verify(attempt, times(1)).append(threadId, SupportAuthor.TEACHER, "hello", null);
    }
}
