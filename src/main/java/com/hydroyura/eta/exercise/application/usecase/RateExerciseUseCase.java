package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedback;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import java.time.Clock;
import java.util.Objects;

/**
 * Оценка сгенерированного упражнения: создание, переоценка и идемпотентный повтор одной и той же
 * оценки (без записи). Сохранение — upsert, поэтому гонка двойного нажатия не даёт нарушения PK.
 */
public class RateExerciseUseCase implements RateExercise {

    private final ExerciseRepository exerciseRepository;

    private final ExerciseFeedbackRepository feedbackRepository;

    private final Clock clock;

    public RateExerciseUseCase(ExerciseRepository exerciseRepository,
            ExerciseFeedbackRepository feedbackRepository, Clock clock) {
        this.exerciseRepository = Objects.requireNonNull(exerciseRepository, "exerciseRepository must not be null");
        this.feedbackRepository = Objects.requireNonNull(feedbackRepository,
                "feedbackRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public RateExerciseResult execute(RateExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        var exercise = exerciseRepository.findById(command.exerciseId())
                .orElseThrow(() -> new ExerciseNotFoundException(command.exerciseId()));
        var existing = feedbackRepository.findByExerciseId(command.exerciseId());

        boolean changed;
        if (existing.isEmpty()) {
            feedbackRepository.save(ExerciseFeedback.create(command.exerciseId(), command.teacherId(),
                    command.rating(), clock.instant()));
            changed = true;
        } else if (existing.get().getRating() == command.rating()) {
            changed = false;
        } else {
            existing.get().changeRating(command.rating(), clock.instant());
            feedbackRepository.save(existing.get());
            changed = true;
        }
        return new RateExerciseResult(command.rating(), exercise.getType(), changed);
    }
}
