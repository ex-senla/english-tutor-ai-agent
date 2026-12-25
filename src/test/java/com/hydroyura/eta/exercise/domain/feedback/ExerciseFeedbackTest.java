package com.hydroyura.eta.exercise.domain.feedback;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExerciseFeedbackTest {

    private static final Instant FIRST = Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant SECOND = Instant.parse("2026-01-02T11:30:00Z");

    @Test
    void createShouldKeepAllFields() {
        var exerciseId = ExerciseId.generate();
        var teacherId = TeacherId.generate();

        var feedback = ExerciseFeedback.create(exerciseId, teacherId, FeedbackRating.GOOD, FIRST);

        assertThat(feedback.getExerciseId()).isEqualTo(exerciseId);
        assertThat(feedback.getTeacherId()).isEqualTo(teacherId);
        assertThat(feedback.getRating()).isEqualTo(FeedbackRating.GOOD);
        assertThat(feedback.getRatedAt()).isEqualTo(FIRST);
    }

    @Test
    void changeRatingShouldReplaceValueAndTimeButKeepAuthor() {
        var feedback = ExerciseFeedback.create(ExerciseId.generate(), TeacherId.generate(), FeedbackRating.GOOD,
                FIRST);

        feedback.changeRating(FeedbackRating.BAD, SECOND);

        assertThat(feedback.getRating()).isEqualTo(FeedbackRating.BAD);
        assertThat(feedback.getRatedAt()).isEqualTo(SECOND);
    }

    @Test
    void createShouldRejectNullArgumentsWithFieldName() {
        var exerciseId = ExerciseId.generate();
        var teacherId = TeacherId.generate();

        assertThatThrownBy(() -> ExerciseFeedback.create(null, teacherId, FeedbackRating.GOOD, FIRST))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("exerciseId");
        assertThatThrownBy(() -> ExerciseFeedback.create(exerciseId, null, FeedbackRating.GOOD, FIRST))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("teacherId");
        assertThatThrownBy(() -> ExerciseFeedback.create(exerciseId, teacherId, null, FIRST))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("rating");
        assertThatThrownBy(() -> ExerciseFeedback.create(exerciseId, teacherId, FeedbackRating.GOOD, null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("ratedAt");
    }

    @Test
    void changeRatingShouldRejectNullArguments() {
        var feedback = ExerciseFeedback.create(ExerciseId.generate(), TeacherId.generate(), FeedbackRating.GOOD,
                FIRST);

        assertThatThrownBy(() -> feedback.changeRating(null, SECOND))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("rating");
        assertThatThrownBy(() -> feedback.changeRating(FeedbackRating.BAD, null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("ratedAt");
    }

    @Test
    void domainFeedbackPackageShouldStayFrameworkFree() throws IOException {
        var directory = Path.of("src", "main", "java", "com", "hydroyura", "eta", "exercise", "domain", "feedback");
        try (var paths = Files.walk(directory)) {
            for (var file : paths.filter(path -> path.toString().endsWith(".java")).toList()) {
                var source = Files.readString(file);
                assertThat(source).as(file.toString())
                        .doesNotContain("import org.springframework")
                        .doesNotContain("import jakarta.persistence")
                        .doesNotContain("import javax.persistence");
            }
        }
    }
}
