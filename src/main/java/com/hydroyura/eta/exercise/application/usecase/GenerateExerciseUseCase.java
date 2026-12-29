package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTypeUnavailableException;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@Slf4j
public class GenerateExerciseUseCase implements GenerateExercise {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final ExerciseDraftComposer composer;

    private final FindWords findWords;

    private final PersistGeneratedExercise persist;

    private final TopicAccess topicAccess;

    public GenerateExerciseUseCase(ExerciseDraftComposer composer, FindWords findWords,
            PersistGeneratedExercise persist, TopicAccess topicAccess) {
        this.composer = Objects.requireNonNull(composer, "composer must not be null");
        this.findWords = Objects.requireNonNull(findWords, "findWords must not be null");
        this.persist = Objects.requireNonNull(persist, "persist must not be null");
        this.topicAccess = Objects.requireNonNull(topicAccess, "topicAccess must not be null");
    }

    @Override
    public ExerciseDto execute(GenerateExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        if (!command.type().isGenerationAllowed()) {
            throw new ExerciseTypeUnavailableException(command.type());
        }

        // Авторитетная защита (design D10, D21): сначала доступность темы (TopicUnavailableException),
        // затем план преподавателя (TopicAccessDeniedException) — до findWords, LLM и любой записи;
        // выполняется на каждом вызове, включая регенерацию с замечанием. Для «без темы» политика
        // разрешает сразу, не читая план (issue #103, design D4).
        topicAccess.requireAccess(command.teacherId(), command.topic());

        var words = findWords.findByDictionaryIdAndWordIds(command.dictionaryId(), command.wordIds());

        var exercise = Exercise.create(ExerciseId.generate(), command.type(), command.topic(),
                command.thematicTopic(), command.wordIds());

        var wordDataList = words.stream()
                .map(wp -> new WordData(wp.value(), wp.translations(), wp.partOfSpeech().name()))
                .toList();
        var wordDataSet = Set.copyOf(wordDataList);

        // Сборка черновика (LLM ↔ детерминированная) вне транзакции и вне retry.
        var draft = composer.compose(command, wordDataSet);
        exercise.setContent(draft.content());
        exercise.setExpectedAnswers(draft.expectedAnswers());
        exercise.setItems(draft.items());

        // write-единица (save) повторяется целиком при конфликте по Exercise; на повторе INSERT
        // упражнения предыдущей попытки откачен вместе с транзакцией.
        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                persist.execute(exercise);
                failure = null;
                break;
            } catch (OptimisticLockingFailureException e) {
                failure = e;
                log.warn("Optimistic lock conflict persisting generated exercise, attempt {}/{}",
                        attemptNumber, MAX_ATTEMPTS, e);
                if (attemptNumber < MAX_ATTEMPTS) {
                    sleepBeforeRetry();
                }
            }
        }
        if (failure != null) {
            throw failure;
        }

        return new ExerciseDto(exercise.getId(), exercise.getType(), exercise.getTopic(),
                exercise.getThematicTopic(), exercise.getContent(), exercise.getExpectedAnswers(),
                exercise.getItems(), exercise.getStatus());
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(RETRY_BACKOFF_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
