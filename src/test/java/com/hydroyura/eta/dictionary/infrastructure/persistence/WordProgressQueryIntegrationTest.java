package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.dictionary.FindWordProgress;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressQuery;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressSummary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционные проверки read-порта {@link FindWordProgress} на синтетических событиях журнала
 * с точными {@code occurred_at} (issue #104, test-plan §3.8).
 */
class WordProgressQueryIntegrationTest extends PostgresIntegrationTestBase {

    private static final Instant FROM = Instant.parse("2026-01-10T00:00:00Z");

    private static final Instant TO = Instant.parse("2026-01-17T00:00:00Z");

    @Autowired
    private FindWordProgress findWordProgress;

    @Test
    void shouldComputePeriodSlicesWithInclusiveBoundariesAndPointInTimeSlice() {
        var dictionaryId = seedDictionary();
        var otherDictionaryId = seedDictionary();

        var zebra = seedWord(dictionaryId, "zebra", List.of("зебра"), 3, 3, FROM.minusMillis(1));
        seedEvent(zebra, "LEARNED", FROM);

        var apple = seedWord(dictionaryId, "Apple", List.of("яблоко", "фрукт"), 3, 3, FROM);
        seedEvent(apple, "LEARNED", FROM.plusMillis(1));
        seedEvent(apple, "LEARNED", TO);

        var run = seedWord(dictionaryId, "run", List.of("бежать"), 3, 0, TO);
        seedEvent(run, "NEW", FROM.minusMillis(1));

        var book = seedWord(dictionaryId, "book", List.of("книга"), 3, 3, TO.plusMillis(1));
        seedEvent(book, "NEW", FROM.minusSeconds(3600));
        seedEvent(book, "LEARNED", FROM.minusMillis(1));

        var cat = seedWord(dictionaryId, "cat", List.of("кот"), 3, 3, TO.plusMillis(1));
        seedEvent(cat, "LEARNED", TO.plusMillis(1));

        var foreign = seedWord(otherDictionaryId, "dog", List.of("собака"), 3, 3, FROM);
        seedEvent(foreign, "LEARNED", FROM);

        var summary = findWordProgress.findProgress(
                new WordProgressQuery(dictionaryId, Optional.of(FROM), TO));

        assertThat(summary.addedInPeriod()).isEqualTo(2);
        assertThat(summary.learnedWords()).extracting(item -> item.value())
                .containsExactly("Apple", "zebra");
        assertThat(summary.learnedWords().get(0).translations()).containsExactly("яблоко", "фрукт");
        assertThat(summary.learnedWords().get(0).partOfSpeech()).isEqualTo(PartOfSpeech.NOUN);
        assertThat(summary.learnedWords().get(0).lastLearnedAt()).isEqualTo(TO);
        assertThat(summary.learnedWords().get(1).lastLearnedAt()).isEqualTo(FROM);

        assertThat(summary.current()).isEqualTo(new DictionaryStats(5, 1, 0, 4));
        // Срез на начало периода: событие ровно в FROM входит и в период, и в срез (F6, double count).
        assertThat(summary.atStart()).isEqualTo(new DictionaryStats(3, 1, 0, 2));

        var allTime = findWordProgress.findProgress(
                new WordProgressQuery(dictionaryId, Optional.empty(), TO));
        assertThat(allTime.atStart()).isEqualTo(new DictionaryStats(0, 0, 0, 0));
        assertThat(allTime.addedInPeriod()).isEqualTo(3);
        assertThat(allTime.learnedWords()).extracting(item -> item.value())
                .containsExactly("Apple", "book", "zebra");
    }

    @Test
    void currentStatsShouldMatchStatusRulesAtBoundaries() {
        var dictionaryId = seedDictionary();
        seedWord(dictionaryId, "new", List.of("новый"), 3, 0, FROM);
        seedWord(dictionaryId, "progress", List.of("прогресс"), 3, 1, FROM);
        seedWord(dictionaryId, "learned", List.of("выучен"), 3, 3, FROM);
        seedWord(dictionaryId, "over", List.of("сверх"), 3, 4, FROM);

        var summary = findWordProgress.findProgress(
                new WordProgressQuery(dictionaryId, Optional.of(FROM), TO));

        assertThat(summary.current()).isEqualTo(new DictionaryStats(4, 1, 1, 2));
        assertThat(summary.atStart()).isEqualTo(new DictionaryStats(0, 0, 0, 0));
    }

    @Test
    void findWordIdsShouldReturnOnlyDictionaryWordsAndEmptyForUnknownDictionary() {
        var dictionaryId = seedDictionary();
        var apple = seedWord(dictionaryId, "apple", List.of("яблоко"), 3, 0, FROM);
        var run = seedWord(dictionaryId, "run", List.of("бежать"), 3, 0, FROM);
        var other = seedDictionary();
        seedWord(other, "book", List.of("книга"), 3, 0, FROM);

        assertThat(findWordProgress.findWordIds(dictionaryId))
                .containsExactlyInAnyOrder(new WordInfoId(apple), new WordInfoId(run));
        assertThat(findWordProgress.findWordIds(DictionaryId.generate())).isEmpty();

        var empty = findWordProgress.findProgress(
                new WordProgressQuery(DictionaryId.generate(), Optional.of(FROM), TO));
        assertThat(empty).isEqualTo(new WordProgressSummary(
                0, List.of(), new DictionaryStats(0, 0, 0, 0), new DictionaryStats(0, 0, 0, 0)));
    }

    private DictionaryId seedDictionary() {
        var id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO dictionary (id, name, version) VALUES (?, ?, 0)", id, "Dict");
        return new DictionaryId(id);
    }

    private UUID seedWord(DictionaryId dictionaryId, String value, List<String> translations, int target,
            int current, Instant createdAt) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                        current_repetitions, reset_count, created_at, next_review_at)
                VALUES (?, ?, ?, 'NOUN', ?, ?, 0, ?, (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date)
                """, id, dictionaryId.value(), value, target, current, timestamptz(createdAt));
        for (int i = 0; i < translations.size(); i++) {
            jdbcTemplate.update(
                    "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, ?)",
                    id, translations.get(i), i);
        }
        return id;
    }

    private void seedEvent(UUID wordId, String status, Instant occurredAt) {
        jdbcTemplate.update(
                "INSERT INTO word_info_status_event (word_info_id, status, occurred_at) VALUES (?, ?, ?)",
                wordId, status, timestamptz(occurredAt));
    }

    private static OffsetDateTime timestamptz(Instant instant) {
        return OffsetDateTime.ofInstant(instant, java.time.ZoneOffset.UTC);
    }
}
