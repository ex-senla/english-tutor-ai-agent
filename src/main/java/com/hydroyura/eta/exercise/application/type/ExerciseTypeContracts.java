package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Реестр контрактов типов упражнений. Старт приложения падает, если у какого-либо значения
 * {@link ExerciseType} нет ровно одного контракта: новый тип нельзя добавить «наполовину».
 */
public class ExerciseTypeContracts {

    private final Map<ExerciseType, ExerciseTypeContract> byType = new EnumMap<>(ExerciseType.class);

    public ExerciseTypeContracts(Collection<? extends ExerciseTypeContract> contracts) {
        Objects.requireNonNull(contracts, "contracts must not be null");
        for (var contract : contracts) {
            var previous = byType.put(contract.type(), contract);
            if (previous != null) {
                throw new IllegalStateException("More than one exercise type contract for " + contract.type()
                        + ": " + previous.getClass().getName() + ", " + contract.getClass().getName());
            }
        }
        for (var type : ExerciseType.values()) {
            if (!byType.containsKey(type)) {
                throw new IllegalStateException("No exercise type contract for " + type);
            }
        }
    }

    public ExerciseTypeContract forType(ExerciseType type) {
        Objects.requireNonNull(type, "type must not be null");
        return byType.get(type);
    }

    public List<ExerciseTypeContract> all() {
        return List.copyOf(byType.values());
    }
}
