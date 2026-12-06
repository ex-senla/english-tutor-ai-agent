package com.hydroyura.eta.exercise.api.exercise;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: упражнение с указанным идентификатором не найдено. Находится в
 * {@code exercise.api.exercise}, чтобы быть доступным другим модулям через named interface
 * {@code exercise} без нарушения границ Modulith.
 */
public class ExerciseNotFoundException extends DomainException {

    public ExerciseNotFoundException(ExerciseId exerciseId) {
        super("Exercise not found: " + exerciseId);
    }
}
