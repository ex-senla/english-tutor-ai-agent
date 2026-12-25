package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedback;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RateExerciseUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant EARLIER = Instant.parse("2025-12-31T09:00:00Z");

    private ExerciseRepository exerciseRepository;

    private ExerciseFeedbackRepository feedbackRepository;

    private RateExerciseUseCase useCase;

    private final TeacherId teacherId = TeacherId.generate();

    @BeforeEach
    void setUp() {
        exerciseRepository = mock(ExerciseRepository.class);
        feedbackRepository = mock(ExerciseFeedbackRepository.class);
        useCase = new RateExerciseUseCase(exerciseRepository, feedbackRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateFeedbackWhenNoneExists() {
        var exercise = exercise(ExerciseType.FILL_IN_THE_BLANK);
        when(exerciseRepository.findById(exercise.getId())).thenReturn(Optional.of(exercise));
        when(feedbackRepository.findByExerciseId(exercise.getId())).thenReturn(Optional.empty());
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = useCase.execute(
                new RateExerciseCommand(exercise.getId(), teacherId, FeedbackRating.GOOD));

        assertThat(result).isEqualTo(new RateExerciseResult(FeedbackRating.GOOD, ExerciseType.FILL_IN_THE_BLANK,
                true));
        var captor = ArgumentCaptor.forClass(ExerciseFeedback.class);
        verify(feedbackRepository).save(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getExerciseId()).isEqualTo(exercise.getId());
        assertThat(saved.getTeacherId()).isEqualTo(teacherId);
        assertThat(saved.getRating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(saved.getRatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void shouldTakeExerciseTypeFromExercise(ExerciseType type) {
        var exercise = exercise(type);
        when(exerciseRepository.findById(exercise.getId())).thenReturn(Optional.of(exercise));
        when(feedbackRepository.findByExerciseId(exercise.getId())).thenReturn(Optional.empty());
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = useCase.execute(new RateExerciseCommand(exercise.getId(), teacherId, FeedbackRating.BAD));

        assertThat(result.type()).isEqualTo(type);
        assertThat(result.rating()).isEqualTo(FeedbackRating.BAD);
        assertThat(result.changed()).isTrue();
    }

    @Test
    void shouldBeIdempotentWithoutSavingOnSameRating() {
        var exercise = exercise(ExerciseType.FILL_IN_THE_BLANK);
        var existing = ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.GOOD, EARLIER);
        when(exerciseRepository.findById(exercise.getId())).thenReturn(Optional.of(exercise));
        when(feedbackRepository.findByExerciseId(exercise.getId())).thenReturn(Optional.of(existing));

        var result = useCase.execute(new RateExerciseCommand(exercise.getId(), teacherId, FeedbackRating.GOOD));

        assertThat(result.changed()).isFalse();
        assertThat(result.rating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(existing.getRatedAt()).isEqualTo(EARLIER);
        verify(feedbackRepository, never()).save(any());
    }

    @Test
    void shouldSaveChangedRatingAndUpdateTime() {
        var exercise = exercise(ExerciseType.MULTIPLE_CHOICE);
        var existing = ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.BAD, EARLIER);
        when(exerciseRepository.findById(exercise.getId())).thenReturn(Optional.of(exercise));
        when(feedbackRepository.findByExerciseId(exercise.getId())).thenReturn(Optional.of(existing));
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = useCase.execute(new RateExerciseCommand(exercise.getId(), teacherId, FeedbackRating.GOOD));

        assertThat(result.changed()).isTrue();
        assertThat(result.rating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(existing.getRating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(existing.getRatedAt()).isEqualTo(NOW);
        verify(feedbackRepository).save(existing);
    }

    @Test
    void shouldThrowWhenExerciseDoesNotExistWithoutTouchingFeedback() {
        var missingId = ExerciseId.generate();
        when(exerciseRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(
                new RateExerciseCommand(missingId, teacherId, FeedbackRating.GOOD)))
                .isInstanceOf(ExerciseNotFoundException.class);

        verifyNoInteractions(feedbackRepository);
    }

    @Test
    void shouldNotFailWhenSecondInsertRaceHappensSaveIsUpsert() {
        var exercise = exercise(ExerciseType.FILL_IN_THE_BLANK);
        when(exerciseRepository.findById(exercise.getId())).thenReturn(Optional.of(exercise));
        when(feedbackRepository.findByExerciseId(exercise.getId())).thenReturn(Optional.empty());
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var first = useCase.execute(new RateExerciseCommand(exercise.getId(), teacherId, FeedbackRating.GOOD));
        var second = useCase.execute(new RateExerciseCommand(exercise.getId(), teacherId, FeedbackRating.BAD));

        assertThat(first.changed()).isTrue();
        assertThat(second.changed()).isTrue();
        verify(feedbackRepository, times(2)).save(any());
    }

    private static Exercise exercise(ExerciseType type) {
        return Exercise.create(ExerciseId.generate(), type, new CatalogTopic("present-simple"), null, Set.of());
    }
}
