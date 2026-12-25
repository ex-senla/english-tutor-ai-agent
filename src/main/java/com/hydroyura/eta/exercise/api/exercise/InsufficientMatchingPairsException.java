package com.hydroyura.eta.exercise.api.exercise;

import java.util.Objects;

/**
 * Доменное исключение детерминированной генерации {@code MATCHING}: после исключений осталось
 * меньше пар «слово — перевод», чем требует контракт (issue #103, design D8). Наследник
 * {@link ExerciseGenerationException}, но перехватывается чат-ботом раньше общего исключения
 * генерации, чтобы не сбрасывать выбор слов (F7).
 */
public class InsufficientMatchingPairsException extends ExerciseGenerationException {

    private final int availablePairs;

    private final int requiredPairs;

    public InsufficientMatchingPairsException(int availablePairs, int requiredPairs) {
        super("matching requires at least " + requiredPairs + " pairs but found " + availablePairs);
        this.availablePairs = availablePairs;
        this.requiredPairs = requiredPairs;
    }

    public int availablePairs() {
        return availablePairs;
    }

    public int requiredPairs() {
        return requiredPairs;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof InsufficientMatchingPairsException other)) {
            return false;
        }
        return availablePairs == other.availablePairs && requiredPairs == other.requiredPairs;
    }

    @Override
    public int hashCode() {
        return Objects.hash(availablePairs, requiredPairs);
    }
}
