package com.hydroyura.eta.exercise.domain.interactive;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InteractiveExerciseTest {

    private static final Duration TIME_LIMIT = Duration.ofMinutes(30);

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Test
    void shouldPublishInPublishedState() {
        var exercise = publish(NOW, plusMinutes(60));

        assertThat(exercise.getStatus()).isEqualTo(InteractiveStatus.PUBLISHED);
        assertThat(exercise.hasStarted()).isFalse();
        assertThat(exercise.getAttemptsUsed()).isZero();
        assertThat(exercise.getFinalItemResults()).isEmpty();
    }

    @Test
    void startShouldTransitionOnce() {
        var exercise = publish(NOW, plusMinutes(60));

        assertThat(exercise.start(NOW)).isTrue();
        assertThat(exercise.getStatus()).isEqualTo(InteractiveStatus.IN_PROGRESS);
        assertThat(exercise.getStartedAt()).isEqualTo(NOW);

        assertThat(exercise.start(plusMinutes(10))).isFalse();
        assertThat(exercise.getStartedAt()).isEqualTo(NOW);
    }

    @Test
    void ttlShouldExpireAtBoundary() {
        var expiresAt = plusMinutes(60);
        var exercise = publish(NOW, expiresAt);

        assertThat(exercise.isTtlExpired(plusMinutes(59))).isFalse();
        assertThat(exercise.isTtlExpired(expiresAt)).isTrue();
    }

    @Test
    void windowShouldExpireWithoutStart() {
        var exercise = publish(NOW, plusMinutes(60));

        assertThat(exercise.isWindowExpired(NOW, TIME_LIMIT)).isTrue();
    }

    @Test
    void windowShouldExpireAfterTimeLimit() {
        var exercise = publish(NOW, plusMinutes(60));
        exercise.start(NOW);

        assertThat(exercise.isWindowExpired(plusMinutes(29), TIME_LIMIT)).isFalse();
        assertThat(exercise.isWindowExpired(plusMinutes(30), TIME_LIMIT)).isTrue();
    }

    @Test
    void intermediateAttemptShouldNotComplete() {
        var exercise = publish(NOW, plusMinutes(60));
        exercise.start(NOW);

        var finalAttempt = exercise.recordAttempt(List.of(true, false), 50, false, 2, plusMinutes(1));

        assertThat(finalAttempt).isFalse();
        assertThat(exercise.getAttemptsUsed()).isEqualTo(1);
        assertThat(exercise.getStatus()).isEqualTo(InteractiveStatus.IN_PROGRESS);
        assertThat(exercise.getFinalItemResults()).isEmpty();
    }

    @Test
    void passedAttemptShouldCompleteWithStoredResult() {
        var exercise = publish(NOW, plusMinutes(60));
        exercise.start(NOW);

        var finalAttempt = exercise.recordAttempt(List.of(true, true), 100, true, 2, plusMinutes(1));

        assertThat(finalAttempt).isTrue();
        assertThat(exercise.getStatus()).isEqualTo(InteractiveStatus.COMPLETED);
        assertThat(exercise.getScorePercent()).isEqualTo(100);
        assertThat(exercise.isPassed()).isTrue();
        assertThat(exercise.getFinalItemResults()).containsExactly(true, true);
        assertThat(exercise.getCompletedAt()).isEqualTo(plusMinutes(1));
    }

    @Test
    void exhaustedAttemptsShouldComplete() {
        var exercise = publish(NOW, plusMinutes(60));
        exercise.start(NOW);
        exercise.recordAttempt(List.of(false), 0, false, 2, plusMinutes(1));

        var finalAttempt = exercise.recordAttempt(List.of(false), 0, false, 2, plusMinutes(2));

        assertThat(finalAttempt).isTrue();
        assertThat(exercise.getAttemptsUsed()).isEqualTo(2);
        assertThat(exercise.getStatus()).isEqualTo(InteractiveStatus.COMPLETED);
        assertThat(exercise.isPassed()).isFalse();
    }

    private static Instant plusMinutes(int minutes) {
        return NOW.plus(Duration.ofMinutes(minutes));
    }

    private InteractiveExercise publish(Instant createdAt, Instant expiresAt) {
        return InteractiveExercise.publish(InteractiveExerciseId.generate(), ExerciseId.generate(),
                DictionaryId.generate(), 1L, "Anna", "hash", createdAt, expiresAt);
    }
}
