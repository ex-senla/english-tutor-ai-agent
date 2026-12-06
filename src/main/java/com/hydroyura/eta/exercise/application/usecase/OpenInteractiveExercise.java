package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
import java.util.Optional;

public interface OpenInteractiveExercise {

    Optional<ExerciseSolvePageModel> open(String token);
}
