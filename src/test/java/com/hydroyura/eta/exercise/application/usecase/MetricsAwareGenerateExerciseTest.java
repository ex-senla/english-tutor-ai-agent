package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetricsAwareGenerateExerciseTest {

    private GenerateExercise delegate;

    private SimpleMeterRegistry meterRegistry;

    private MetricsAwareGenerateExercise decorator;

    @BeforeEach
    void setUp() {
        delegate = mock(GenerateExercise.class);
        meterRegistry = new SimpleMeterRegistry();
        decorator = new MetricsAwareGenerateExercise(delegate, meterRegistry);
    }

    @Test
    void shouldIncrementSuccessCounterForFillInTheBlank() {
        when(delegate.execute(any())).thenReturn(null);

        decorator.execute(command(ExerciseType.FILL_IN_THE_BLANK));

        assertThat(counter("fill_in_the_blank", "success")).isEqualTo(1);
        assertThat(counter("fill_in_the_blank", "error")).isZero();
    }

    @Test
    void shouldIncrementSuccessCounterForMultipleChoice() {
        when(delegate.execute(any())).thenReturn(null);

        decorator.execute(command(ExerciseType.MULTIPLE_CHOICE));

        assertThat(counter("multiple_choice", "success")).isEqualTo(1);
    }

    @Test
    void shouldIncrementErrorCounterAndRethrow() {
        when(delegate.execute(any())).thenThrow(new ExerciseGenerationException("boom"));

        assertThatThrownBy(() -> decorator.execute(command(ExerciseType.FILL_IN_THE_BLANK)))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessage("boom");

        assertThat(counter("fill_in_the_blank", "error")).isEqualTo(1);
        assertThat(counter("fill_in_the_blank", "success")).isZero();
    }

    @Test
    void shouldCountUnavailableTopicAsSeparateOutcomeNotAsError() {
        when(delegate.execute(any())).thenThrow(new TopicUnavailableException("future-simple"));

        assertThatThrownBy(() -> decorator.execute(command(ExerciseType.FILL_IN_THE_BLANK)))
                .isInstanceOf(TopicUnavailableException.class);

        assertThat(counter("fill_in_the_blank", "topic_unavailable")).isEqualTo(1);
        assertThat(counter("fill_in_the_blank", "error")).isZero();
        assertThat(counter("fill_in_the_blank", "success")).isZero();
    }

    @Test
    void shouldCountAccessDenialSeparatelyAndNotAsSuccessOrError() {
        when(delegate.execute(any())).thenThrow(new TopicAccessDeniedException("present-continuous",
                AccessTier.PREMIUM));

        assertThatThrownBy(() -> decorator.execute(command(ExerciseType.FILL_IN_THE_BLANK)))
                .isInstanceOf(TopicAccessDeniedException.class);

        var denied = meterRegistry.find("eta.exercise.access.denied").tag("tier", "premium").counter();
        assertThat(denied).isNotNull();
        assertThat(denied.count()).isEqualTo(1);
        assertThat(counter("fill_in_the_blank", "success")).isZero();
        assertThat(counter("fill_in_the_blank", "error")).isZero();
        assertThat(counter("fill_in_the_blank", "topic_unavailable")).isZero();
        assertThat(meterRegistry.find("eta.llm.call").meters()).isEmpty();
    }

    private double counter(String type, String outcome) {
        var counter = meterRegistry.find("eta.exercise.generation")
                .tag("type", type)
                .tag("outcome", outcome)
                .counter();
        return counter == null ? 0 : counter.count();
    }

    private static GenerateExerciseCommand command(ExerciseType type) {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, type, new CatalogTopic("present-simple"),
                null,
                DictionaryId.generate(), "B1", Set.of());
    }
}
