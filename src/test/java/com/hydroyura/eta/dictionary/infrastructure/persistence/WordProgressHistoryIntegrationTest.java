package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionaryCommand;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.dictionary.api.dictionary.ResetWordLearning;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционные проверки журнала прогресса слов на реальном PostgreSQL (issue #104):
 * запись событий только при смене статуса, append-only, отсутствие дублей при optimistic-retry,
 * неизменность {@code created_at}.
 */
class WordProgressHistoryIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private CreateDictionary createDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private IncrementWordRepetitions incrementWordRepetitions;

    @Autowired
    private ResetWordLearning resetWordLearning;

    @Autowired
    private UpdateWordInDictionary updateWordInDictionary;

    @Autowired
    private DictionaryRepository dictionaryRepository;

    @Test
    void shouldWriteEventsOnlyOnStatusChangesAndKeepAppendOnly() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("Dict"));
        var beforeAdd = Instant.now();
        var wordId = addWordToDictionary.execute(new AddWordCommand(dictionaryId, "apple", List.of("яблоко"),
                PartOfSpeech.NOUN));
        var afterAdd = Instant.now();

        var createdAt = createdAt(wordId);
        assertThat(createdAt).isBetween(beforeAdd, afterAdd);
        var initial = events(wordId);
        assertThat(initial).hasSize(1);
        assertThat(initial.get(0).status()).isEqualTo("NEW");
        assertThat(initial.get(0).occurredAt()).isEqualTo(createdAt);

        incrementWordRepetitions.execute(dictionaryId, Set.of(wordId));
        var afterFirst = events(wordId);
        assertThat(afterFirst).extracting(EventRow::status).containsExactly("NEW", "IN_PROGRESS");
        assertThat(afterFirst.get(1).occurredAt()).isAfterOrEqualTo(createdAt);

        incrementWordRepetitions.execute(dictionaryId, Set.of(wordId));
        var afterLearned = events(wordId);
        assertThat(afterLearned).extracting(EventRow::status).containsExactly("NEW", "IN_PROGRESS", "LEARNED");

        incrementWordRepetitions.execute(dictionaryId, Set.of(wordId));
        assertThat(events(wordId)).hasSize(3);

        var snapshotBeforeReset = events(wordId);
        resetWordLearning.execute(dictionaryId, wordId);
        var afterReset = events(wordId);
        assertThat(afterReset).hasSize(4);
        assertThat(afterReset.get(3).status()).isEqualTo("NEW");
        assertThat(afterReset.subList(0, 3)).isEqualTo(snapshotBeforeReset);

        updateWordInDictionary.execute(new UpdateWordCommand(dictionaryId, "apple", List.of("груша", "плод"),
                PartOfSpeech.NOUN));
        assertThat(events(wordId)).hasSize(4);
        assertThat(createdAt(wordId)).isEqualTo(createdAt);
        assertThat(translations(wordId)).containsExactly("груша", "плод");

        var loaded = dictionaryRepository.findById(dictionaryId).orElseThrow();
        assertThat(loaded.getWordInfos()).singleElement()
                .satisfies(word -> assertThat(word.getCreatedAt()).isEqualTo(createdAt));
        dictionaryRepository.save(loaded);
        assertThat(createdAt(wordId)).isEqualTo(createdAt);
    }

    @Test
    void concurrentIncrementRetryShouldNotCreateDuplicateEvents() throws Exception {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("Dict"));
        var wordId = addWordToDictionary.execute(new AddWordCommand(dictionaryId, "apple", List.of("яблоко"),
                PartOfSpeech.NOUN));

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> increment = () -> {
                start.await();
                incrementWordRepetitions.execute(dictionaryId, Set.of(wordId));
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
        assertThat(events(wordId)).extracting(EventRow::status)
                .containsExactly("NEW", "IN_PROGRESS", "LEARNED");
    }

    private Instant createdAt(WordInfoId wordId) {
        return jdbcTemplate.queryForObject(
                "SELECT created_at FROM word_info WHERE id = ?",
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class).toInstant(), wordId.value());
    }

    private List<EventRow> events(WordInfoId wordId) {
        return jdbcTemplate.query(
                "SELECT id, status, occurred_at FROM word_info_status_event "
                        + "WHERE word_info_id = ? ORDER BY id",
                (rs, rowNum) -> new EventRow(
                        rs.getLong("id"),
                        rs.getString("status"),
                        rs.getObject("occurred_at", OffsetDateTime.class).toInstant()),
                wordId.value());
    }

    private List<String> translations(WordInfoId wordId) {
        return jdbcTemplate.query(
                "SELECT translation FROM word_info_translation WHERE word_info_id = ? ORDER BY position",
                (rs, rowNum) -> rs.getString(1), wordId.value());
    }

    private record EventRow(long id, String status, Instant occurredAt) {
    }
}
