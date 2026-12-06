package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

class DictionaryOptimisticLockingIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private DictionaryRepository repository;

    @Autowired
    private IncrementWordRepetitions incrementWordRepetitions;

    private final DictionaryId dictId = DictionaryId.generate();

    private final WordInfoId wordId = WordInfoId.generate();

    @Test
    void shouldIncrementDictionaryVersionByOneOnUpdate() {
        var dictionary = dictionaryWithWord("apple", Set.of("яблоко"));
        repository.save(dictionary);

        var before = jdbcTemplate.queryForObject(
                "SELECT version FROM dictionary WHERE id = ?", Long.class, dictionary.getId().value());

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        loaded.getWordInfos().iterator().next().incrementRepetition();
        repository.save(loaded);

        var after = jdbcTemplate.queryForObject(
                "SELECT version FROM dictionary WHERE id = ?", Long.class, dictionary.getId().value());

        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void concurrentModificationShouldBeDetectedAsOptimisticLockingFailure() {
        var dictionary = dictionaryWithWord("apple", Set.of("яблоко"));
        repository.save(dictionary);

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = repository.findById(dictionary.getId()).orElseThrow();
        snapshotA.getWordInfos().iterator().next().incrementRepetition();
        repository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = repository.findById(dictionary.getId()).orElseThrow();
        snapshotB.getWordInfos().iterator().next().incrementRepetition();
        repository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void concurrentIncrementsShouldNotLoseUpdates() throws Exception {
        var dictionary = dictionaryWithWord("apple", Set.of("яблоко"));
        repository.save(dictionary);
        var wordId = dictionary.getWordInfos().iterator().next().getId();

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> increment = () -> {
                start.await();
                incrementWordRepetitions.execute(dictionary.getId(), Set.of(wordId));
                return null;
            };

            var first = executor.submit(increment);
            var second = executor.submit(increment);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        var repetitions = jdbcTemplate.queryForObject(
                "SELECT current_repetitions FROM word_info WHERE id = ?", Integer.class, wordId.value());
        assertThat(repetitions).isEqualTo(2);
    }

    @Test
    void unchangedSaveShouldNotRecreateTranslations() {
        repository.save(dictionary(Set.of("яблоко", "яблочко")));

        var before = translations(wordId);

        clearStatistics();
        var loaded = repository.findById(dictId).orElseThrow();
        loaded.getWordInfos().iterator().next().incrementRepetition();
        repository.save(loaded);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(translations(wordId)).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void addingTranslationShouldInsertExactlyOneRow() {
        repository.save(dictionary(Set.of("яблоко")));

        var before = translations(wordId);

        clearStatistics();
        repository.save(dictionary(Set.of("яблоко", "яблочко")));

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        var after = translations(wordId);
        assertThat(after).contains("яблоко", "яблочко");
        assertThat(after).hasSize(before.size() + 1);
    }

    @Test
    void removingTranslationShouldDeleteExactlyOneRow() {
        repository.save(dictionary(Set.of("яблоко", "яблочко")));

        repository.save(dictionary(Set.of("яблоко")));

        var after = translations(wordId);
        assertThat(after).hasSize(1).containsExactly("яблоко");
    }

    private List<String> translations(WordInfoId wordId) {
        return jdbcTemplate.queryForList(
                "SELECT translation FROM word_info_translation WHERE word_info_id = ? ORDER BY translation",
                String.class, wordId.value());
    }

    private Dictionary dictionary(Set<String> translations) {
        var dictionary = new Dictionary(dictId, new HashSet<>(), "Dict");
        dictionary.addWord(WordInfo.restore(wordId, new Word("apple"), translations,
                PartOfSpeech.NOUN, 10, 0, 0));
        return dictionary;
    }

    private Dictionary dictionaryWithWord(String value, Set<String> translations) {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        dictionary.addWord(WordInfo.restore(WordInfoId.generate(), new Word(value), translations,
                PartOfSpeech.NOUN, 10, 0, 0));
        return dictionary;
    }
}
