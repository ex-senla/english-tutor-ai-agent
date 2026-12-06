package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.interactive.ExerciseResultPageModel;

/**
 * Результат сабмита интерактивного упражнения.
 */
public record SubmitInteractiveExerciseResult(
        Outcome outcome,
        ExerciseResultPageModel result
) {

    public enum Outcome {
        LINK_INVALID,
        TIME_EXPIRED,
        RESULT
    }

    public static SubmitInteractiveExerciseResult linkInvalid() {
        return new SubmitInteractiveExerciseResult(Outcome.LINK_INVALID, null);
    }

    public static SubmitInteractiveExerciseResult timeExpired() {
        return new SubmitInteractiveExerciseResult(Outcome.TIME_EXPIRED, null);
    }

    public static SubmitInteractiveExerciseResult result(ExerciseResultPageModel model) {
        return new SubmitInteractiveExerciseResult(Outcome.RESULT, model);
    }
}
