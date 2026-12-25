package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.RecordWordReview;
import com.hydroyura.eta.dictionary.domain.word.ReviewSchedule;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import com.hydroyura.eta.testsupport.SqlStatementRecorder;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DictionaryOptimisticLockingIntegrationTest extends PostgresIntegrationTestBase {

    private static final String TABLE = "word_info_translation";

    @Autowired
    private DictionaryRepository repository;

    @Autowired
    private RecordWordReview recordWordReview;

    @Autowired
    private Clock dictionaryClock;

    private final DictionaryId dictId = DictionaryId.generate();

    private final WordInfoId wordId = WordInfoId.generate();

    @Test
    void shouldIncrementDictionaryVersionByOneOnUpdate() {
        var dictionary = dictionaryWithWord("apple", List.of("яблоко"));
        repository.save(dictionary);

        var before = jdbcTemplate.queryForObject(
                "SELECT version FROM dictionary WHERE id = ?", Long.class, dictionary.getId().value());

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        loaded.getWordInfos().iterator().next().recordCorrectReview(today());
        repository.save(loaded);

        var after = jdbcTemplate.queryForObject(
                "SELECT version FROM dictionary WHERE id = ?", Long.class, dictionary.getId().value());

        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void concurrentModificationShouldBeDetectedAsOptimisticLockingFailure() {
        var dictionary = dictionaryWithWord("apple", List.of("яблоко"));
        repository.save(dictionary);

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = repository.findById(dictionary.getId()).orElseThrow();
        snapshotA.getWordInfos().iterator().next().recordCorrectReview(today());
        repository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = repository.findById(dictionary.getId()).orElseThrow();
        snapshotB.getWordInfos().iterator().next().recordCorrectReview(today());
        repository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void concurrentIncrementsShouldNotLoseUpdates() throws Exception {
        var dictionary = dictionaryWithWord("apple", List.of("яблоко"));
        repository.save(dictionary);
        var wordId = dictionary.getWordInfos().iterator().next().getId();

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> increment = () -> {
                start.await();
                recordWordReview.execute(dictionary.getId(), Set.of(wordId), Set.of());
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
    void unchangedSaveShouldNotExecuteAnyDmlOnTranslations() {
        repository.save(dictionary(List.of("яблоко", "яблочко")));
        var before = rows(wordId);

        clearStatistics();
        var dml = record(() -> {
            var loaded = repository.findById(dictId).orElseThrow();
            loaded.getWordInfos().iterator().next().recordCorrectReview(today());
            repository.save(loaded);
        });

        assertThat(dml).as("DML по word_info_translation: %s", dml).isEmpty();
        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(rows(wordId)).isEqualTo(before);
        assertPositionInvariant(wordId);
    }

    @Test
    void addingTranslationShouldInsertExactlyOneRow() {
        repository.save(dictionary(List.of("яблоко")));

        clearStatistics();
        var dml = record(() -> repository.save(dictionary(List.of("яблоко", "яблочко"))));

        assertThat(count(dml, "insert into " + TABLE)).isEqualTo(1);
        assertThat(count(dml, "delete from " + TABLE)).isZero();
        assertThat(count(dml, "update " + TABLE)).isZero();
        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(translations(wordId)).containsExactly("яблоко", "яблочко");
        assertPositionInvariant(wordId);
    }

    @Test
    void insertingTranslationInMiddleShouldInsertOneAndShiftOnlyMovedRows() {
        repository.save(dictionary(List.of("книга", "том")));

        clearStatistics();
        var dml = record(() -> repository.save(dictionary(List.of("книга", "повесть", "том"))));

        assertThat(count(dml, "insert into " + TABLE)).isEqualTo(1);
        assertThat(count(dml, "delete from " + TABLE)).isZero();
        assertThat(count(dml, "update " + TABLE)).isEqualTo(1);
        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(translations(wordId)).containsExactly("книга", "повесть", "том");
        assertPositionInvariant(wordId);
    }

    @Test
    void removingTranslationShouldDeleteExactlyOneRow() {
        repository.save(dictionary(List.of("яблоко", "яблочко")));
        var pairsBefore = pairs(wordId);

        var dml = record(() -> repository.save(dictionary(List.of("яблоко"))));

        assertThat(count(dml, "insert into " + TABLE)).isZero();
        assertThat(count(dml, "delete from " + TABLE)).isEqualTo(1);
        assertThat(translations(wordId)).containsExactly("яблоко");
        assertThat(pairs(wordId)).containsExactlyElementsOf(
                pairsBefore.stream().filter(pair -> pair.endsWith("|яблоко")).toList());
        assertPositionInvariant(wordId);
    }

    @Test
    void reorderShouldOnlyUpdatePositionWithoutInsertOrDelete() {
        repository.save(dictionary(List.of("книга", "том")));
        var pairsBefore = pairs(wordId);

        clearStatistics();
        var dml = record(() -> repository.save(dictionary(List.of("том", "книга"))));

        assertThat(count(dml, "insert into " + TABLE)).isZero();
        assertThat(count(dml, "delete from " + TABLE)).isZero();
        assertThat(count(dml, "update " + TABLE)).isEqualTo(2);
        assertThat(dml).allSatisfy(sql -> {
            assertThat(sql).startsWith("update " + TABLE + " set position=?");
            assertThat(sql).doesNotContain("set translation");
            assertThat(sql).doesNotContain("set word_info_id");
        });
        assertThat(statistics().getCollectionRecreateCount()).isZero();

        assertThat(pairs(wordId)).containsExactlyInAnyOrderElementsOf(pairsBefore);
        assertThat(translations(wordId)).containsExactly("том", "книга");
        assertPositionInvariant(wordId);

        clearSession();
        var reloaded = repository.findById(dictId).orElseThrow();
        assertThat(reloaded.getWordInfos().iterator().next().getTranslations())
                .containsExactly("том", "книга");
    }

    @Test
    void mixedChangeShouldInsertDeleteAndShiftOnlyAffectedRows() {
        repository.save(dictionary(List.of("книга", "том", "повесть")));

        clearStatistics();
        var dml = record(() -> repository.save(dictionary(List.of("повесть", "фолиант", "книга"))));

        assertThat(count(dml, "insert into " + TABLE)).isEqualTo(1);
        assertThat(count(dml, "delete from " + TABLE)).isEqualTo(1);
        assertThat(count(dml, "update " + TABLE)).isEqualTo(2);
        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(translations(wordId)).containsExactly("повесть", "фолиант", "книга");
        assertPositionInvariant(wordId);

        clearSession();
        var reloaded = repository.findById(dictId).orElseThrow();
        assertThat(reloaded.getWordInfos().iterator().next().getTranslations())
                .containsExactly("повесть", "фолиант", "книга");
    }

    @Test
    void repeatedSaveOfReorderShouldPerformNoDml() {
        repository.save(dictionary(List.of("книга", "том")));
        repository.save(dictionary(List.of("том", "книга")));

        var dml = record(() -> repository.save(dictionary(List.of("том", "книга"))));

        assertThat(dml).as("повторное сохранение того же состояния: %s", dml).isEmpty();
        assertPositionInvariant(wordId);
    }

    @Test
    void twoSequentialReordersWithoutReloadShouldKeepDomainOrder() {
        repository.save(dictionary(List.of("книга", "том", "повесть")));

        var firstDml = record(() -> repository.save(dictionary(List.of("повесть", "том", "книга"))));
        assertThat(count(firstDml, "insert into " + TABLE)).isZero();
        assertThat(count(firstDml, "delete from " + TABLE)).isZero();
        assertThat(translations(wordId)).containsExactly("повесть", "том", "книга");
        assertPositionInvariant(wordId);

        var secondDml = record(() -> repository.save(dictionary(List.of("том", "книга", "повесть"))));
        assertThat(count(secondDml, "insert into " + TABLE)).isZero();
        assertThat(count(secondDml, "delete from " + TABLE)).isZero();
        assertThat(translations(wordId)).containsExactly("том", "книга", "повесть");
        assertPositionInvariant(wordId);
    }

    @Test
    void duplicateTranslationPairShouldBeRejectedByPrimaryKey() {
        repository.save(dictionary(List.of("книга", "том")));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, ?)",
                wordId.value(), "книга", 2))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertPositionInvariant(wordId);
    }

    @Test
    void caseSensitiveTranslationsShouldBeStoredAsTwoRowsWithDifferentPositions() {
        var dml = record(() -> repository.save(dictionary(List.of("Книга", "книга"))));

        assertThat(count(dml, "insert into " + TABLE)).isEqualTo(2);
        assertThat(translations(wordId)).containsExactly("Книга", "книга");
        assertThat(rows(wordId)).extracting(row -> row.get("position")).containsExactly(0, 1);
    }

    private List<String> record(Runnable action) {
        SqlStatementRecorder.start();
        try {
            action.run();
        } finally {
            SqlStatementRecorder.stop();
        }
        return SqlStatementRecorder.dmlOn(TABLE);
    }

    private static long count(List<String> dml, String prefix) {
        return dml.stream().filter(sql -> sql.startsWith(prefix)).count();
    }

    private List<String> translations(WordInfoId wordId) {
        return jdbcTemplate.queryForList(
                "SELECT translation FROM word_info_translation WHERE word_info_id = ? ORDER BY position",
                String.class, wordId.value());
    }

    private LocalDate today() {
        return ReviewSchedule.today(dictionaryClock);
    }

    private List<Map<String, Object>> rows(WordInfoId wordId) {
        return jdbcTemplate.queryForList(
                "SELECT word_info_id, translation, position FROM word_info_translation "
                        + "WHERE word_info_id = ? ORDER BY position",
                wordId.value());
    }

    private List<String> pairs(WordInfoId wordId) {
        return jdbcTemplate.queryForList(
                "SELECT word_info_id || '|' || translation FROM word_info_translation "
                        + "WHERE word_info_id = ? ORDER BY translation",
                String.class, wordId.value());
    }

    private void assertPositionInvariant(WordInfoId wordId) {
        var positions = rows(wordId).stream()
                .map(row -> ((Number) row.get("position")).intValue())
                .toList();
        assertThat(positions)
                .as("position переводов слова %s должны быть уникальны и непрерывны 0..n-1", wordId.value())
                .containsExactlyElementsOf(IntStream.range(0, positions.size()).boxed().toList());
    }

    private Dictionary dictionary(List<String> translations) {
        var dictionary = new Dictionary(dictId, new HashSet<>(), "Dict");
        dictionary.addWord(WordInfo.restore(wordId, new Word("apple"), translations,
                PartOfSpeech.NOUN, 10, 0, 0, LocalDate.of(2026, 3, 10)));
        return dictionary;
    }

    private Dictionary dictionaryWithWord(String value, List<String> translations) {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        dictionary.addWord(WordInfo.restore(WordInfoId.generate(), new Word(value), translations,
                PartOfSpeech.NOUN, 10, 0, 0, LocalDate.of(2026, 3, 10)));
        return dictionary;
    }
}
