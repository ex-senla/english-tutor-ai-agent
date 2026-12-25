package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackOverview;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedback;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ExerciseFeedbackPersistenceIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private ExerciseFeedbackRepository feedbackRepository;

    @Autowired
    private ExerciseFeedbackQuery feedbackQuery;

    @Test
    void shouldSaveAndReloadFeedback() {
        var exercise = saveExercise(ExerciseType.FILL_IN_THE_BLANK, "present-simple");
        var teacherId = TeacherId.generate();
        var ratedAt = Instant.parse("2026-01-01T10:00:00Z");

        feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.GOOD, ratedAt));
        clearSession();

        var loaded = feedbackRepository.findByExerciseId(exercise.getId()).orElseThrow();
        assertThat(loaded.getExerciseId()).isEqualTo(exercise.getId());
        assertThat(loaded.getTeacherId()).isEqualTo(teacherId);
        assertThat(loaded.getRating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(loaded.getRatedAt()).isEqualTo(ratedAt);
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback", String.class))
                .isEqualTo("GOOD");
    }

    @Test
    void shouldUpdateSameRowOnReRating() {
        var exercise = saveExercise(ExerciseType.MULTIPLE_CHOICE, "past-simple");
        var teacherId = TeacherId.generate();
        feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.BAD,
                Instant.parse("2026-01-01T10:00:00Z")));

        var loaded = feedbackRepository.findByExerciseId(exercise.getId()).orElseThrow();
        loaded.changeRating(FeedbackRating.GOOD, Instant.parse("2026-01-02T11:00:00Z"));
        feedbackRepository.save(loaded);
        clearSession();

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise_feedback", Integer.class)).isEqualTo(1);
        var reloaded = feedbackRepository.findByExerciseId(exercise.getId()).orElseThrow();
        assertThat(reloaded.getRating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(reloaded.getRatedAt()).isEqualTo(Instant.parse("2026-01-02T11:00:00Z"));
    }

    @Test
    void twoConsecutiveSavesWithoutReloadShouldUpsertWithoutIntegrityViolation() {
        var exercise = saveExercise(ExerciseType.FILL_IN_THE_BLANK, "present-continuous");
        var teacherId = TeacherId.generate();

        assertThatCode(() -> {
            feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.GOOD,
                    Instant.parse("2026-01-01T10:00:00Z")));
            feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.BAD,
                    Instant.parse("2026-01-02T10:00:00Z")));
        }).doesNotThrowAnyException();

        clearSession();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise_feedback", Integer.class)).isEqualTo(1);
        var reloaded = feedbackRepository.findByExerciseId(exercise.getId()).orElseThrow();
        assertThat(reloaded.getRating()).isEqualTo(FeedbackRating.BAD);
        assertThat(reloaded.getRatedAt()).isEqualTo(Instant.parse("2026-01-02T10:00:00Z"));
    }

    @Test
    void recentByRatingShouldCarryTotalCountWithLimitTen() {
        var teacherId = TeacherId.generate();
        var start = Instant.parse("2026-01-01T10:00:00Z");
        for (var i = 0; i < 15; i++) {
            var exercise = saveExercise(ExerciseType.FILL_IN_THE_BLANK, "present-simple");
            feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), teacherId, FeedbackRating.BAD,
                    start.plusSeconds(i)));
        }

        var recent = feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10);

        assertThat(recent).hasSize(10);
        assertThat(recent).allSatisfy(entry -> assertThat(entry.totalForRating()).isEqualTo(15L));
        assertThat(recent.getFirst().ratedAt()).isEqualTo(start.plusSeconds(14));
        assertThat(recent.getLast().ratedAt()).isEqualTo(start.plusSeconds(5));
    }

    @Test
    void existingExerciseWithoutFeedbackShouldStayValidAndBeVisibleAfterReload() {
        var exercise = saveExercise(ExerciseType.FILL_IN_THE_BLANK, "present-simple");

        assertThat(feedbackRepository.findByExerciseId(exercise.getId())).isEmpty();
        feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), TeacherId.generate(), FeedbackRating.BAD,
                Instant.parse("2026-01-01T10:00:00Z")));
        clearSession();

        ExerciseFeedbackOverview overview = feedbackQuery.overview();
        assertThat(overview.recentBad()).hasSize(1);
        assertThat(overview.totalBad()).isEqualTo(1L);
        assertThat(overview.aggregates()).hasSize(1);
    }

    @Test
    void deletingExerciseShouldCascadeFeedback() {
        var exercise = saveExercise(ExerciseType.FILL_IN_THE_BLANK, "present-simple");
        feedbackRepository.save(ExerciseFeedback.create(exercise.getId(), TeacherId.generate(), FeedbackRating.GOOD,
                Instant.parse("2026-01-01T10:00:00Z")));

        jdbcTemplate.update("DELETE FROM exercise WHERE id = ?", exercise.getId().value());

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise_feedback", Integer.class)).isZero();
    }

    private Exercise saveExercise(ExerciseType type, String topicSlug) {
        var exercise = Exercise.create(ExerciseId.generate(), type, new CatalogTopic(topicSlug), null, Set.of());
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("answer"));
        exercise.setItems(List.of());
        return exerciseRepository.save(exercise);
    }
}
