package com.hydroyura.eta.exercise.api.interactive;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import java.util.Objects;

/**
 * Команда публикации интерактивного упражнения по одобренной версии.
 *
 * <p>Поля {@code dictionaryId}/{@code teacherChatId}/{@code studentName} снимаются в момент
 * публикации из контекста чата, потому что модуль {@code exercise} не может ссылаться на типы
 * модуля {@code student}, а уведомление должно приходить в тот же чат учителя.</p>
 */
public record PublishInteractiveExerciseCommand(
        ExerciseId exerciseId,
        DictionaryId dictionaryId,
        Long teacherChatId,
        String studentName
) {

    public PublishInteractiveExerciseCommand {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(teacherChatId, "teacherChatId must not be null");
        studentName = studentName == null ? "" : studentName;
    }
}
