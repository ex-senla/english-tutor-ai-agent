package com.hydroyura.eta.exercise.application.usecase;

import java.util.Map;

public interface SubmitInteractiveExercise {

    SubmitInteractiveExerciseResult submit(String token, Map<String, String> form);
}
