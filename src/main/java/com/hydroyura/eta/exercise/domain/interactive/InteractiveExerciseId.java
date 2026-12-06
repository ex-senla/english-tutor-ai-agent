package com.hydroyura.eta.exercise.domain.interactive;

import java.util.Objects;
import java.util.UUID;

public record InteractiveExerciseId(UUID value) {

    public InteractiveExerciseId {
        Objects.requireNonNull(value, "InteractiveExerciseId must not be null");
    }

    public static InteractiveExerciseId generate() {
        return new InteractiveExerciseId(UUID.randomUUID());
    }
}
