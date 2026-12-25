package com.hydroyura.eta.exercise.domain.feedback;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.Objects;
import lombok.Getter;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Identity;

/**
 * Оценка сгенерированного упражнения преподавателем: одна запись на упражнение, переоценка
 * меняет значение и время, автор — преподаватель, поставивший оценку.
 */
@Getter
@Entity
public class ExerciseFeedback {

    @Identity
    private ExerciseId exerciseId;

    private TeacherId teacherId;

    private FeedbackRating rating;

    private Instant ratedAt;

    private ExerciseFeedback() {
    }

    public static ExerciseFeedback create(ExerciseId exerciseId, TeacherId teacherId, FeedbackRating rating,
            Instant ratedAt) {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(teacherId, "teacherId must not be null");
        Objects.requireNonNull(rating, "rating must not be null");
        Objects.requireNonNull(ratedAt, "ratedAt must not be null");

        var feedback = new ExerciseFeedback();
        feedback.exerciseId = exerciseId;
        feedback.teacherId = teacherId;
        feedback.rating = rating;
        feedback.ratedAt = ratedAt;
        return feedback;
    }

    /**
     * Переоценка упражнения: новое значение и новое время оценки; автор не меняется.
     */
    public void changeRating(FeedbackRating rating, Instant ratedAt) {
        Objects.requireNonNull(rating, "rating must not be null");
        Objects.requireNonNull(ratedAt, "ratedAt must not be null");
        this.rating = rating;
        this.ratedAt = ratedAt;
    }
}
