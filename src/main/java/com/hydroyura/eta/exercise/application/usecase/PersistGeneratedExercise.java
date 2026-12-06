package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка персистентной write-единицы генерации упражнения:
 * {@code save(exercise)}. Заменяет {@code TransactionTemplate} и повторяется целиком при
 * оптимистическом конфликте по {@code Exercise} (см. {@code GenerateExerciseUseCase}).
 *
 * <p>Начисление повторений из генерации удалено (issue #97): прогресс слов начисляется только
 * по финальному сабмиту интерактивного упражнения.</p>
 */
@RequiredArgsConstructor
@Transactional
public class PersistGeneratedExercise {

    private final ExerciseRepository repository;

    public void execute(Exercise exercise) {
        repository.save(exercise);
    }
}
