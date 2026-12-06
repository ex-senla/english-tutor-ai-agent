package com.hydroyura.eta.exercise.api.interactive;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: для указанной версии упражнения уже существует активная ссылка.
 * Guard идемпотентности публикации не даёт создать вторую активную ссылку на один
 * {@code exerciseId}.
 */
public class InteractiveExerciseAlreadyPublishedException extends DomainException {

    public InteractiveExerciseAlreadyPublishedException(ExerciseId exerciseId) {
        super("Interactive exercise already published: " + exerciseId);
    }
}
