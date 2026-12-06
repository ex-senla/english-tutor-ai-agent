package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExerciseOptimisticLockingIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private ExerciseRepository repository;

    @Autowired
    private CheckExercise checkExercise;

    @Test
    void shouldIncrementExerciseVersionByOneOnUpdate() {
        var exercise = exerciseWithWords(WordInfoId.generate());
        repository.save(exercise);

        var before = version(exercise.getId());

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        loaded.markAnswered();
        repository.save(loaded);

        assertThat(version(exercise.getId())).isEqualTo(before + 1);
    }

    @Test
    void concurrentModificationShouldBeDetectedAsOptimisticLockingFailure() {
        var exercise = exerciseWithWords(WordInfoId.generate());
        repository.save(exercise);

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = repository.findById(exercise.getId()).orElseThrow();
        snapshotA.markAnswered();
        repository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = repository.findById(exercise.getId()).orElseThrow();
        snapshotB.markChecked();
        repository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void concurrentChecksShouldNotRegressStatus() throws Exception {
        var exercise = checkedExercise("travelled");
        repository.save(exercise);

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> check = () -> {
                start.await();
                checkExercise.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled")));
                return null;
            };

            var first = executor.submit(check);
            var second = executor.submit(check);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(repository.findById(exercise.getId()).orElseThrow().getStatus())
                .isEqualTo(ExerciseStatus.CHECKED);
    }

    @Test
    void unchangedSaveShouldNotRecreateExerciseWords() {
        var exercise = exerciseWithWords(WordInfoId.generate(), WordInfoId.generate());
        repository.save(exercise);

        var before = wordInfoIds(exercise.getId());

        clearStatistics();
        var loaded = repository.findById(exercise.getId()).orElseThrow();
        loaded.markAnswered();
        repository.save(loaded);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(wordInfoIds(exercise.getId())).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void addingWordShouldInsertExactlyOneRow() {
        var exercise = exerciseWithWords(WordInfoId.generate());
        repository.save(exercise);

        var before = wordInfoIds(exercise.getId());
        var newWord = WordInfoId.generate();

        clearStatistics();
        var loaded = repository.findById(exercise.getId()).orElseThrow();
        var extended = Exercise.create(loaded.getId(), loaded.getType(), loaded.getTopic(), loaded.getThematicTopic(),
                merge(loaded.getWordInfoIds(), newWord));
        extended.setContent(loaded.getContent());
        extended.setExpectedAnswers(loaded.getExpectedAnswers());
        extended.setItems(loaded.getItems());
        if (loaded.getStatus() == ExerciseStatus.ANSWERED) {
            extended.markAnswered();
        } else if (loaded.getStatus() == ExerciseStatus.CHECKED) {
            extended.markChecked();
        }
        repository.save(extended);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(wordInfoIds(exercise.getId())).hasSize(before.size() + 1).contains(newWord.value());
    }

    @Test
    void removingWordShouldDeleteExactlyOneRow() {
        var keep = WordInfoId.generate();
        var remove = WordInfoId.generate();
        var exercise = exerciseWithWords(keep, remove);
        repository.save(exercise);

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        var fewer = Exercise.create(loaded.getId(), loaded.getType(), loaded.getTopic(), loaded.getThematicTopic(),
                Set.of(keep));
        repository.save(fewer);

        assertThat(wordInfoIds(exercise.getId())).containsExactly(keep.value());
    }

    private List<UUID> wordInfoIds(ExerciseId exerciseId) {
        return jdbcTemplate.queryForList(
                "SELECT word_info_id FROM exercise_word_info WHERE exercise_id = ? ORDER BY word_info_id",
                UUID.class, exerciseId.value());
    }

    private Long version(ExerciseId exerciseId) {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM exercise WHERE id = ?", Long.class, exerciseId.value());
    }

    private Exercise exerciseWithWords(WordInfoId... words) {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("topic"), null, Set.of(words));
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("answer"));
        exercise.setItems(List.of());
        return exercise;
    }

    private Exercise checkedExercise(String answer) {
        var exercise = exerciseWithWords(WordInfoId.generate());
        exercise.setExpectedAnswers(List.of(answer));
        exercise.setItems(List.of(new ExerciseItem("I ___ every day.", List.of("travelled", "went"), answer)));
        return exercise;
    }

    private static Set<WordInfoId> merge(Set<WordInfoId> base, WordInfoId extra) {
        var result = new java.util.HashSet<>(base);
        result.add(extra);
        return result;
    }
}
