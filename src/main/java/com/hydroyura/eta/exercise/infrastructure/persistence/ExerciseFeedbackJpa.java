package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "exercise_feedback")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExerciseFeedbackJpa {

    @Id
    @Column(name = "exercise_id", nullable = false)
    UUID exerciseId;

    @Column(name = "teacher_id", nullable = false)
    UUID teacherId;

    @Enumerated(EnumType.STRING)
    @Column(name = "rating", nullable = false, length = 8)
    FeedbackRating rating;

    @Column(name = "rated_at", nullable = false)
    Instant ratedAt;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExerciseFeedbackJpa other)) {
            return false;
        }
        return exerciseId != null && Objects.equals(exerciseId, other.exerciseId);
    }

    @Override
    public int hashCode() {
        return exerciseId == null ? 0 : exerciseId.hashCode();
    }
}
