package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка персистентной write-единицы генерации упражнения:
 * {@code save(exercise)} + инкременты повторений. Заменяет {@code TransactionTemplate} и
 * повторяется целиком при оптимистическом конфликте по словарю (см. D7).
 */
@RequiredArgsConstructor
@Transactional
public class PersistGeneratedExerciseAttempt {

    private final ExerciseRepository repository;

    private final IncrementWordRepetitions incrementWordRepetitions;

    public void execute(Exercise exercise, DictionaryId dictionaryId, Set<WordInfoId> usedIds) {
        repository.save(exercise);
        incrementWordRepetitions.execute(dictionaryId, usedIds);
    }
}
