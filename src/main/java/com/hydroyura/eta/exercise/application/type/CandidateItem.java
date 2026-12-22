package com.hydroyura.eta.exercise.application.type;

import java.util.List;
import java.util.Objects;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Нейтральный пункт, разобранный из ответа LLM до проверки: общая форма для всех типов упражнений.
 * Отсутствующее текстовое поле представлено пустой строкой, отсутствующие варианты — пустым списком;
 * проверку на непустоту выполняет общий валидатор ({@code ExerciseValidator}) и контракт типа
 * ({@link ExerciseTypeContract#validateItem}).
 *
 * @param sentence предложение (для пунктов с пропуском — с {@code ___})
 * @param options  варианты ответа (пусто, если тип вариантов не использует)
 * @param answer   правильный ответ
 */
@ValueObject
public record CandidateItem(String sentence, List<String> options, String answer) {

    public CandidateItem {
        sentence = Objects.requireNonNullElse(sentence, "");
        answer = Objects.requireNonNullElse(answer, "");
        options = options == null ? List.of() : List.copyOf(options);
    }
}
