package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseResult;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import com.hydroyura.eta.exercise.application.port.ExerciseGenerator;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExerciseUseCaseRetryTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/test-grammar-topics.json");

    @Test
    void checkShouldRecoverAfterOptimisticLockConflict() {
        var attempt = mock(CheckExerciseAttempt.class);
        var cmd = new CheckExerciseCommand(ExerciseId.generate(), "answer");
        var result = new CheckExerciseResult(true, "1) ✅", exerciseDto());
        when(attempt.execute(cmd))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenReturn(result);

        assertThat(new CheckExerciseUseCase(attempt).execute(cmd)).isEqualTo(result);
        verify(attempt, times(2)).execute(cmd);
    }

    @Test
    void checkShouldRethrowWhenAttemptsExhausted() {
        var attempt = mock(CheckExerciseAttempt.class);
        var cmd = new CheckExerciseCommand(ExerciseId.generate(), "answer");
        var failure = new OptimisticLockingFailureException("conflict");
        when(attempt.execute(cmd)).thenThrow(failure);

        assertThatThrownBy(() -> new CheckExerciseUseCase(attempt).execute(cmd))
                .isSameAs(failure);
        verify(attempt, times(3)).execute(cmd);
    }

    @Test
    void checkShouldNotRetryNonOptimisticFailure() {
        var attempt = mock(CheckExerciseAttempt.class);
        var cmd = new CheckExerciseCommand(ExerciseId.generate(), "answer");
        when(attempt.execute(cmd)).thenThrow(new IllegalArgumentException("bad"));

        assertThatThrownBy(() -> new CheckExerciseUseCase(attempt).execute(cmd))
                .isInstanceOf(IllegalArgumentException.class);
        verify(attempt, times(1)).execute(cmd);
    }

    @Test
    void generateShouldRethrowWhenPersistAttemptsExhausted() {
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenReturn(exerciseDraft());
        var persistAttempt = mock(PersistGeneratedExerciseAttempt.class);
        var failure = new OptimisticLockingFailureException("conflict");
        doThrow(failure).when(persistAttempt).execute(any(), any(), any());

        var useCase = new GenerateExerciseUseCase(generator, new StubFindWords(), CATALOG, persistAttempt);

        assertThatThrownBy(() -> useCase.execute(command()))
                .isSameAs(failure);

        verify(generator, times(1)).generate(any(), any(), any());
        verify(persistAttempt, times(3)).execute(any(), any(), any());
    }

    @Test
    void generateShouldNotRetryNonOptimisticPersistFailure() {
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenReturn(exerciseDraft());
        var persistAttempt = mock(PersistGeneratedExerciseAttempt.class);
        doThrow(new RuntimeException("boom")).when(persistAttempt).execute(any(), any(), any());

        var useCase = new GenerateExerciseUseCase(generator, new StubFindWords(), CATALOG, persistAttempt);

        assertThatThrownBy(() -> useCase.execute(command()))
                .isInstanceOf(RuntimeException.class);

        verify(generator, times(1)).generate(any(), any(), any());
        verify(persistAttempt, times(1)).execute(any(), any(), any());
    }

    private static GenerateExerciseCommand command() {
        return new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"),
                null, DictionaryId.generate(), "A2", Set.of());
    }

    private static ExerciseDto exerciseDto() {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Topic"), null,
                "content", List.of("answer"), List.of(), ExerciseStatus.GENERATED);
    }

    private static ExerciseDraft exerciseDraft() {
        return new ExerciseDraft("content", List.of("answer"), List.of());
    }

    private static class StubFindWords implements com.hydroyura.eta.dictionary.api.dictionary.FindWords {

        @Override
        public Set<com.hydroyura.eta.dictionary.api.word.WordProjection> findByDictionaryId(DictionaryId dictionaryId) {
            return Set.of();
        }

        @Override
        public Set<com.hydroyura.eta.dictionary.api.word.WordProjection> findByDictionaryIdAndWordIds(
                DictionaryId dictionaryId, Set<com.hydroyura.eta.dictionary.api.word.WordInfoId> wordInfoIds) {
            return Set.of();
        }

        @Override
        public com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats getStats(DictionaryId dictionaryId) {
            return new com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats(0, 0, 0, 0);
        }
    }
}
