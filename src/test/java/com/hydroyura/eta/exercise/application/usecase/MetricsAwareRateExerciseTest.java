package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetricsAwareRateExerciseTest {

    private RateExercise delegate;

    private SimpleMeterRegistry meterRegistry;

    private MetricsAwareRateExercise decorator;

    private final RateExerciseCommand command = new RateExerciseCommand(ExerciseId.generate(), TeacherId.generate(),
            FeedbackRating.GOOD);

    @BeforeEach
    void setUp() {
        delegate = mock(RateExercise.class);
        meterRegistry = new SimpleMeterRegistry();
        decorator = new MetricsAwareRateExercise(delegate, meterRegistry);
    }

    @Test
    void shouldIncrementGoodCounterForFillInTheBlank() {
        when(delegate.execute(any())).thenReturn(new RateExerciseResult(FeedbackRating.GOOD,
                ExerciseType.FILL_IN_THE_BLANK, true));

        var result = decorator.execute(command);

        assertThat(result.rating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(counter("good", "fill_in_the_blank")).isEqualTo(1);
        assertThat(meterRegistry.find("eta.exercise.feedback").counters()).hasSize(1);
    }

    @Test
    void shouldIncrementBadCounterForMultipleChoice() {
        when(delegate.execute(any())).thenReturn(new RateExerciseResult(FeedbackRating.BAD,
                ExerciseType.MULTIPLE_CHOICE, true));

        decorator.execute(command);

        assertThat(counter("bad", "multiple_choice")).isEqualTo(1);
    }

    @Test
    void shouldIncrementOnlyNewRatingTagWhenReRated() {
        when(delegate.execute(any()))
                .thenReturn(new RateExerciseResult(FeedbackRating.BAD, ExerciseType.FILL_IN_THE_BLANK, true))
                .thenReturn(new RateExerciseResult(FeedbackRating.GOOD, ExerciseType.FILL_IN_THE_BLANK, true));

        decorator.execute(command);
        decorator.execute(command);

        assertThat(counter("bad", "fill_in_the_blank")).isEqualTo(1);
        assertThat(counter("good", "fill_in_the_blank")).isEqualTo(1);
    }

    @Test
    void shouldNotIncrementWhenChangedIsFalse() {
        when(delegate.execute(any())).thenReturn(new RateExerciseResult(FeedbackRating.GOOD,
                ExerciseType.FILL_IN_THE_BLANK, false));

        decorator.execute(command);

        assertThat(meterRegistry.find("eta.exercise.feedback").counters()).isEmpty();
    }

    @Test
    void shouldNotIncrementAndRethrowWhenDelegateFails() {
        when(delegate.execute(any())).thenThrow(new ExerciseNotFoundException(command.exerciseId()));

        assertThatThrownBy(() -> decorator.execute(command)).isInstanceOf(ExerciseNotFoundException.class);

        assertThat(meterRegistry.find("eta.exercise.feedback").counters()).isEmpty();
    }

    private double counter(String rating, String type) {
        var counter = meterRegistry.find("eta.exercise.feedback")
                .tag("rating", rating)
                .tag("type", type)
                .counter();
        return counter == null ? 0 : counter.count();
    }
}
