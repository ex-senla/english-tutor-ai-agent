package com.hydroyura.eta.dictionary.application.usecase;

import java.util.List;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DictionaryUseCaseRetryTest {

    private final DictionaryId dictionaryId = DictionaryId.generate();

    private final WordInfoId wordInfoId = WordInfoId.generate();

    @Test
    void addWordShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(AddWordToDictionaryAttempt.class);
        var cmd = new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN);
        when(attempt.execute(cmd))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(wordInfoId);

        var result = new AddWordToDictionaryUseCase(attempt).execute(cmd);

        assertThat(result).isEqualTo(wordInfoId);
        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void addWordShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(AddWordToDictionaryAttempt.class);
        var cmd = new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN);
        var failure = new OptimisticLockingFailureException("conflict");
        when(attempt.execute(cmd)).thenThrow(failure);

        assertThatThrownBy(() -> new AddWordToDictionaryUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void addWordShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(AddWordToDictionaryAttempt.class);
        var cmd = new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN);
        when(attempt.execute(cmd)).thenThrow(new IllegalArgumentException("bad"));

        assertThatThrownBy(() -> new AddWordToDictionaryUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }

    @Test
    void recordReviewShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(RecordWordReviewAttempt.class);
        var correct = Set.of(wordInfoId);
        var incorrect = Set.<WordInfoId>of();
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).execute(dictionaryId, correct, incorrect);

        new RecordWordReviewUseCase(attempt).execute(dictionaryId, correct, incorrect);

        verify(attempt, times(2)).execute(dictionaryId, correct, incorrect);
    }

    @Test
    void recordReviewShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(RecordWordReviewAttempt.class);
        var correct = Set.of(wordInfoId);
        var incorrect = Set.<WordInfoId>of();
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).execute(dictionaryId, correct, incorrect);

        assertThatThrownBy(() -> new RecordWordReviewUseCase(attempt).execute(dictionaryId, correct, incorrect))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(dictionaryId, correct, incorrect);
    }

    @Test
    void recordReviewShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(RecordWordReviewAttempt.class);
        var correct = Set.of(wordInfoId);
        var incorrect = Set.<WordInfoId>of();
        doThrow(new IllegalArgumentException("bad")).when(attempt).execute(dictionaryId, correct, incorrect);

        assertThatThrownBy(() -> new RecordWordReviewUseCase(attempt).execute(dictionaryId, correct, incorrect))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(dictionaryId, correct, incorrect);
    }

    @Test
    void resetShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(ResetWordLearningAttempt.class);
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(attempt).execute(dictionaryId, wordInfoId);

        new ResetWordLearningUseCase(attempt).execute(dictionaryId, wordInfoId);

        verify(attempt, times(2)).execute(dictionaryId, wordInfoId);
    }

    @Test
    void resetShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(ResetWordLearningAttempt.class);
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(attempt).execute(dictionaryId, wordInfoId);

        assertThatThrownBy(() -> new ResetWordLearningUseCase(attempt).execute(dictionaryId, wordInfoId))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(dictionaryId, wordInfoId);
    }

    @Test
    void resetShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(ResetWordLearningAttempt.class);
        doThrow(new IllegalArgumentException("bad")).when(attempt).execute(dictionaryId, wordInfoId);

        assertThatThrownBy(() -> new ResetWordLearningUseCase(attempt).execute(dictionaryId, wordInfoId))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(dictionaryId, wordInfoId);
    }
}
