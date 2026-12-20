package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.AddWordToLessonCommand;
import com.hydroyura.eta.student.api.lesson.EndLessonCommand;
import com.hydroyura.eta.student.api.lesson.EndLessonResult;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.ChangeStudentLevelCommand;
import com.hydroyura.eta.student.api.student.DeleteStudentCommand;
import com.hydroyura.eta.student.api.student.StudentId;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudentUseCaseRetryTest {

    private final StudentId studentId = StudentId.generate();

    private final LessonId lessonId = LessonId.generate();

    @Test
    void changeLevelShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(ChangeStudentLevelAttempt.class);
        var cmd = new ChangeStudentLevelCommand(studentId, CefrLevel.B2);
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).execute(cmd);

        new ChangeStudentLevelUseCase(attempt).execute(cmd);

        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void changeLevelShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(ChangeStudentLevelAttempt.class);
        var cmd = new ChangeStudentLevelCommand(studentId, CefrLevel.B2);
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).execute(cmd);

        assertThatThrownBy(() -> new ChangeStudentLevelUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void changeLevelShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(ChangeStudentLevelAttempt.class);
        var cmd = new ChangeStudentLevelCommand(studentId, CefrLevel.B2);
        doThrow(new IllegalArgumentException("bad")).when(attempt).execute(cmd);

        assertThatThrownBy(() -> new ChangeStudentLevelUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }

    @Test
    void deleteShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(DeleteStudentAttempt.class);
        var cmd = new DeleteStudentCommand(studentId);
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).execute(cmd);

        new DeleteStudentUseCase(attempt).execute(cmd);

        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void deleteShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(DeleteStudentAttempt.class);
        var cmd = new DeleteStudentCommand(studentId);
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).execute(cmd);

        assertThatThrownBy(() -> new DeleteStudentUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void deleteShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(DeleteStudentAttempt.class);
        var cmd = new DeleteStudentCommand(studentId);
        doThrow(new IllegalArgumentException("bad")).when(attempt).execute(cmd);

        assertThatThrownBy(() -> new DeleteStudentUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }

    @Test
    void addWordToLessonShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(AddWordToLessonAttempt.class);
        var cmd = new AddWordToLessonCommand(lessonId, WordInfoId.generate());
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).execute(cmd);

        new AddWordToLessonUseCase(attempt).execute(cmd);

        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void addWordToLessonShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(AddWordToLessonAttempt.class);
        var cmd = new AddWordToLessonCommand(lessonId, WordInfoId.generate());
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).execute(cmd);

        assertThatThrownBy(() -> new AddWordToLessonUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void addWordToLessonShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(AddWordToLessonAttempt.class);
        var cmd = new AddWordToLessonCommand(lessonId, WordInfoId.generate());
        doThrow(new IllegalArgumentException("bad")).when(attempt).execute(cmd);

        assertThatThrownBy(() -> new AddWordToLessonUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }

    @Test
    void endLessonShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(EndLessonAttempt.class);
        var cmd = new EndLessonCommand(lessonId);
        var result = new EndLessonResult(Instant.now(), Instant.now(), List.of());
        when(attempt.execute(cmd))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(result);

        assertThat(new EndLessonUseCase(attempt).execute(cmd)).isEqualTo(result);
        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void endLessonShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(EndLessonAttempt.class);
        var cmd = new EndLessonCommand(lessonId);
        var failure = new OptimisticLockingFailureException("conflict");
        when(attempt.execute(cmd)).thenThrow(failure);

        assertThatThrownBy(() -> new EndLessonUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void endLessonShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(EndLessonAttempt.class);
        var cmd = new EndLessonCommand(lessonId);
        when(attempt.execute(cmd)).thenThrow(new IllegalArgumentException("bad"));

        assertThatThrownBy(() -> new EndLessonUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }
}
