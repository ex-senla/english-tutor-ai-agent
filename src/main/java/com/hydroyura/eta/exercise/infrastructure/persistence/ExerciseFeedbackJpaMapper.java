package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedback;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;

final class ExerciseFeedbackJpaMapper {

    ExerciseFeedback toDomain(ExerciseFeedbackJpa entity) {
        return ExerciseFeedback.create(
                new ExerciseId(entity.getExerciseId()),
                new TeacherId(entity.getTeacherId()),
                entity.getRating(),
                entity.getRatedAt());
    }
}
