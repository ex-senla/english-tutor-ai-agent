package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.ExerciseResultPageModel;
import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
import com.hydroyura.eta.exercise.domain.interactive.TokenHasher;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InteractiveExerciseUseCaseRetryTest {

    private static final TokenHasher HASHER = new TokenHasher();

    private static final String TOKEN = "token";

    @Test
    void openShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(OpenInteractiveExerciseAttempt.class);
        var model = new ExerciseSolvePageModel(TOKEN, ExerciseType.FILL_IN_THE_BLANK, "Topic", null, List.of(), 2, 30);
        var hash = HASHER.hash(TOKEN);
        when(attempt.attempt(TOKEN, hash))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(Optional.of(model));

        var result = new OpenInteractiveExerciseUseCase(attempt, HASHER).open(TOKEN);

        assertThat(result).contains(model);
        verify(attempt, times(2)).attempt(TOKEN, hash);
    }

    @Test
    void openShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(OpenInteractiveExerciseAttempt.class);
        var failure = new OptimisticLockingFailureException("conflict");
        when(attempt.attempt(eq(TOKEN), any())).thenThrow(failure);

        assertThatThrownBy(() -> new OpenInteractiveExerciseUseCase(attempt, HASHER).open(TOKEN))
                .isSameAs(failure);
        verify(attempt, times(3)).attempt(eq(TOKEN), any());
    }

    @Test
    void submitShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(SubmitInteractiveExerciseAttempt.class);
        var hash = HASHER.hash(TOKEN);
        var result = SubmitInteractiveExerciseResult.result(
                new ExerciseResultPageModel(TOKEN, List.of(true), 100, true, false, 1, 2));
        when(attempt.attempt(TOKEN, hash, Map.of()))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(result);

        var actual = new SubmitInteractiveExerciseUseCase(attempt, HASHER).submit(TOKEN, Map.of());

        assertThat(actual).isEqualTo(result);
        verify(attempt, times(2)).attempt(TOKEN, hash, Map.of());
    }

    @Test
    void submitShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(SubmitInteractiveExerciseAttempt.class);
        var failure = new OptimisticLockingFailureException("conflict");
        when(attempt.attempt(eq(TOKEN), any(), any())).thenThrow(failure);

        assertThatThrownBy(() -> new SubmitInteractiveExerciseUseCase(attempt, HASHER).submit(TOKEN, Map.of()))
                .isSameAs(failure);
        verify(attempt, times(3)).attempt(eq(TOKEN), any(), any());
    }
}
