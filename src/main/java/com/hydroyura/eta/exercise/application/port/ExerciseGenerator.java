package com.hydroyura.eta.exercise.application.port;

import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import java.util.Set;

/**
 * Порт генерации упражнения LLM-сервисом.
 *
 * <p>Адаптер возвращает только сгенерированный AI-контент в {@link ExerciseDraft} и не
 * назначает идентичность/статус/тему упражнения. Отображаемая тема ({@code displayTopic})
 * вычисляется use case-ом один раз и передаётся параметром; адаптер не зависит от каталога
 * грамматических тем.</p>
 */
public interface ExerciseGenerator {

    ExerciseDraft generate(GenerateExerciseCommand command, String displayTopic, Set<WordData> words);
}
