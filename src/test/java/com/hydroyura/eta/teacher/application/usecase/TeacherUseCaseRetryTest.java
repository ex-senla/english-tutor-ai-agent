package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeacherUseCaseRetryTest {

    private final TeacherId teacherId = TeacherId.generate();

    @Test
    void completeOnboardingShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(CompleteOnboardingAttempt.class);
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).execute(teacherId);

        new CompleteOnboardingUseCase(attempt).execute(teacherId);

        verify(attempt, times(2)).execute(teacherId);
    }

    @Test
    void completeOnboardingShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(CompleteOnboardingAttempt.class);
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).execute(teacherId);

        assertThatThrownBy(() -> new CompleteOnboardingUseCase(attempt).execute(teacherId))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(teacherId);
    }

    @Test
    void completeOnboardingShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(CompleteOnboardingAttempt.class);
        doThrow(new IllegalStateException("bad")).when(attempt).execute(teacherId);

        assertThatThrownBy(() -> new CompleteOnboardingUseCase(attempt).execute(teacherId))
                .isInstanceOf(IllegalStateException.class);
        verify(attempt, times(1)).execute(teacherId);
    }

    @Test
    void createStudentShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(CreateStudentWithDictionaryAttempt.class);
        var cmd = new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь", CefrLevel.B1);
        var studentId = StudentId.generate();
        when(attempt.execute(cmd))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(studentId);

        assertThat(new CreateStudentWithDictionaryUseCase(attempt).execute(cmd)).isEqualTo(studentId);
        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void createStudentShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(CreateStudentWithDictionaryAttempt.class);
        var cmd = new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь", CefrLevel.B1);
        var failure = new OptimisticLockingFailureException("conflict");
        when(attempt.execute(cmd)).thenThrow(failure);

        assertThatThrownBy(() -> new CreateStudentWithDictionaryUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void createStudentShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(CreateStudentWithDictionaryAttempt.class);
        var cmd = new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь", CefrLevel.B1);
        when(attempt.execute(cmd)).thenThrow(new IllegalArgumentException("bad"));

        assertThatThrownBy(() -> new CreateStudentWithDictionaryUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }
}
