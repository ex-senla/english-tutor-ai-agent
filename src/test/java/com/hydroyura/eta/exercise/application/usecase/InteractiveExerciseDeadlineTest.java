package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.RecordWordReview;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseResult;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseNotifier;
import com.hydroyura.eta.exercise.application.config.properties.InteractiveExerciseProperties;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class InteractiveExerciseDeadlineTest {

    private static final Instant STARTED = Instant.parse("2026-01-01T10:00:00Z");

    private static final Duration WINDOW = Duration.ofMinutes(30);

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void exactTtlAndSolveWindowRejectBeforeReadingAnswers(ExerciseType type) {
        var shortTtl = STARTED.plus(Duration.ofMinutes(10));
        assertAttempt(type, shortTtl, shortTtl.minusMillis(1), SubmitInteractiveExerciseResult.Outcome.RESULT, true);
        assertAttempt(type, shortTtl, shortTtl, SubmitInteractiveExerciseResult.Outcome.LINK_INVALID, false);
        var longTtl = STARTED.plus(Duration.ofDays(7));
        var windowEnd = STARTED.plus(WINDOW);
        assertAttempt(type, longTtl, windowEnd.minusMillis(1), SubmitInteractiveExerciseResult.Outcome.RESULT, true);
        assertAttempt(type, longTtl, windowEnd, SubmitInteractiveExerciseResult.Outcome.TIME_EXPIRED, true);
    }

    private void assertAttempt(ExerciseType type, Instant ttl, Instant now,
            SubmitInteractiveExerciseResult.Outcome expected, boolean opens) {
        var publications = mock(InteractiveExerciseRepository.class);
        var exercises = mock(ExerciseRepository.class);
        var check = mock(CheckExercise.class);
        var reviews = mock(RecordWordReview.class);
        var dictionary = mock(FindWords.class);
        var notifier = mock(InteractiveExerciseNotifier.class);
        var exercise = Exercise.create(ExerciseId.generate(), type, new CatalogTopic("present-simple"), null, Set.of());
        exercise.setItems(List.of(new ExerciseItem("Prompt", List.of(), "key")));
        var interactive = InteractiveExercise.publish(InteractiveExerciseId.generate(), exercise.getId(),
                DictionaryId.generate(), 1L, "Anna", "test-hash", STARTED.minusSeconds(1), ttl);
        interactive.start(STARTED);
        when(publications.findByTokenHash("test-hash")).thenReturn(Optional.of(interactive));
        when(exercises.findById(exercise.getId())).thenReturn(Optional.of(exercise));
        when(check.execute(any())).thenReturn(new CheckExerciseResult(false, "", null, List.of(false)));
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var properties = new InteractiveExerciseProperties();
        properties.setTimeLimit(WINDOW);
        properties.setAttempts(2);
        var topics = mock(ExerciseTopics.class);
        when(topics.displayTopic(any())).thenReturn("Present Simple");
        var opened = new OpenInteractiveExerciseAttempt(publications, exercises, topics, notifier, properties, clock)
                .attempt("test-token", "test-hash");
        assertThat(opened.isPresent()).isEqualTo(opens);
        clearInvocations(exercises);
        var result = new SubmitInteractiveExerciseAttempt(publications, exercises, check, dictionary,
                reviews, notifier, properties, clock).attempt("test-token", "test-hash", Map.of("answer0", "wrong"));
        assertThat(result.outcome()).isEqualTo(expected);
        if (expected == SubmitInteractiveExerciseResult.Outcome.RESULT) {
            verify(check).execute(any());
            verify(publications).save(interactive);
        } else {
            verifyNoInteractions(exercises, check);
            verify(publications, never()).save(any());
            assertThat(interactive.getAttemptsUsed()).isZero();
        }
        verifyNoInteractions(reviews, dictionary, notifier);
    }
}
