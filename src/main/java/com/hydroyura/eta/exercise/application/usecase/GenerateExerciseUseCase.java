package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.port.ExerciseGenerator;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@Slf4j
public class GenerateExerciseUseCase implements GenerateExercise {

    private static final int MAX_ATTEMPTS = 3;

    private static final long RETRY_BACKOFF_MILLIS = 50;

    private final ExerciseGenerator generator;

    private final FindWords findWords;

    private final GrammarTopicCatalog topicCatalog;

    private final PersistGeneratedExerciseAttempt persistAttempt;

    public GenerateExerciseUseCase(ExerciseGenerator generator, FindWords findWords,
            GrammarTopicCatalog topicCatalog, PersistGeneratedExerciseAttempt persistAttempt) {
        this.generator = Objects.requireNonNull(generator, "generator must not be null");
        this.findWords = Objects.requireNonNull(findWords, "findWords must not be null");
        this.topicCatalog = Objects.requireNonNull(topicCatalog, "topicCatalog must not be null");
        this.persistAttempt = Objects.requireNonNull(persistAttempt, "persistAttempt must not be null");
    }

    @Override
    public ExerciseDto execute(GenerateExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        if (command.topic() instanceof CatalogTopic catalog && !topicCatalog.exists(catalog.slug())) {
            throw new ExerciseGenerationException("Unknown catalog topic: " + catalog.slug());
        }

        var words = findWords.findByDictionaryIdAndWordIds(command.dictionaryId(), command.wordIds());

        var displayTopic = topicCatalog.displayTopic(command.topic());
        var exercise = Exercise.create(ExerciseId.generate(), command.type(), command.topic(),
                command.thematicTopic(), command.wordIds());

        var wordDataList = words.stream()
                .map(wp -> new WordData(wp.value(), wp.translations(), wp.partOfSpeech().name()))
                .collect(Collectors.toSet());

        // LLM-вызов выполнен вне транзакции и вне retry.
        var draft = generator.generate(command, displayTopic, wordDataList);
        exercise.setContent(draft.content());
        exercise.setExpectedAnswers(draft.expectedAnswers());
        exercise.setItems(draft.items());

        var usedIds = determineUsedWordIds(words, draft.items());

        // write-единица (save + инкременты) повторяется целиком при конфликте словаря; на повторе
        // INSERT упражнения предыдущей попытки откачен вместе с транзакцией (D7).
        OptimisticLockingFailureException failure = null;
        for (int attemptNumber = 1; attemptNumber <= MAX_ATTEMPTS; attemptNumber++) {
            try {
                persistAttempt.execute(exercise, command.dictionaryId(), usedIds);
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
        log.info("Incremented repetitions for used words {}", usedIds);

        return new ExerciseDto(exercise.getId(), exercise.getType(), exercise.getTopic(),
                exercise.getThematicTopic(), exercise.getContent(), exercise.getExpectedAnswers(),
                exercise.getItems(), exercise.getStatus());
    }

    private static Set<WordInfoId> determineUsedWordIds(Set<WordProjection> words, List<ExerciseItem> items) {
        var combined = new StringBuilder();
        for (var item : items) {
            combined.append(item.sentence()).append(' ');
            item.options().forEach(option -> combined.append(option).append(' '));
        }

        return words.stream()
                .filter(word -> containsWord(combined.toString(), word.value()))
                .map(WordProjection::id)
                .collect(Collectors.toSet());
    }

    private static boolean containsWord(String text, String word) {
        if (word == null || word.isBlank()) {
            return false;
        }
        var pattern = Pattern.compile("(?i)\\b" + Pattern.quote(word) + "\\b");
        return pattern.matcher(text).find();
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(RETRY_BACKOFF_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
