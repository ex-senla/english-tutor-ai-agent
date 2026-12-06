package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class InteractiveExercisePersistenceRoundTripTest extends PostgresIntegrationTestBase {

    @Autowired
    private InteractiveExerciseRepository repository;

    @Test
    void shouldSaveAndRestoreAllFieldsIncludingJsonbResults() {
        var now = Instant.parse("2026-12-06T10:00:00Z");
        var exercise = InteractiveExercise.publish(InteractiveExerciseId.generate(), ExerciseId.generate(),
                DictionaryId.generate(), 1L, "Anna", "hash", now, now.plusSeconds(3600));
        exercise.start(now.plusSeconds(10));
        exercise.recordAttempt(List.of(true, false), 50, false, 2, now.plusSeconds(20));
        exercise.recordAttempt(List.of(true, true), 100, true, 2, now.plusSeconds(30));

        repository.save(exercise);
        clearSession();

        var restored = repository.findById(exercise.getId()).orElseThrow();

        assertThat(restored.getId()).isEqualTo(exercise.getId());
        assertThat(restored.getExerciseId()).isEqualTo(exercise.getExerciseId());
        assertThat(restored.getDictionaryId()).isEqualTo(exercise.getDictionaryId());
        assertThat(restored.getTeacherChatId()).isEqualTo(1L);
        assertThat(restored.getStudentName()).isEqualTo("Anna");
        assertThat(restored.getTokenHash()).isEqualTo("hash");
        assertThat(restored.getStatus()).isEqualTo(InteractiveStatus.COMPLETED);
        assertThat(restored.getStartedAt()).isEqualTo(now.plusSeconds(10));
        assertThat(restored.getCompletedAt()).isEqualTo(now.plusSeconds(30));
        assertThat(restored.getAttemptsUsed()).isEqualTo(2);
        assertThat(restored.getFinalItemResults()).containsExactly(true, true);
        assertThat(restored.getScorePercent()).isEqualTo(100);
        assertThat(restored.isPassed()).isTrue();
    }

    @Test
    void shouldFindActiveByExerciseIdAndTokenHash() {
        var now = Instant.parse("2026-12-06T10:00:00Z");
        var exerciseId = ExerciseId.generate();
        var exercise = InteractiveExercise.publish(InteractiveExerciseId.generate(), exerciseId,
                DictionaryId.generate(), 1L, "Anna", "hash-1", now, now.plusSeconds(3600));

        repository.save(exercise);

        assertThat(repository.findByTokenHash("hash-1")).isPresent();
        assertThat(repository.findActiveByExerciseId(exerciseId, now)).isPresent();
        assertThat(repository.findActiveByExerciseId(exerciseId, now.plusSeconds(3601))).isEmpty();
    }
}
