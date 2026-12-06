package com.hydroyura.eta.exercise.api.interactive;

import java.util.Objects;

public record PublishedInteractiveExercise(String url) {

    public PublishedInteractiveExercise {
        Objects.requireNonNull(url, "url must not be null");
    }
}
