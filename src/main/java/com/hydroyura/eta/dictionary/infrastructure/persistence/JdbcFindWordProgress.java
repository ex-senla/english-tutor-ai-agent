package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.dictionary.FindWordProgress;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressItem;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressQuery;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressSummary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Проекционный read-адаптер {@link FindWordProgress}: считает срезы и «выучено за период»
 * SQL-запросами по {@code word_info}/{@code word_info_status_event}/{@code word_info_translation},
 * не загружая агрегат {@code Dictionary}.
 */
@Repository
public class JdbcFindWordProgress implements FindWordProgress {

    private static final String CURRENT_STATS_SQL = """
            SELECT count(*) AS total,
                   count(*) FILTER (WHERE current_repetitions < target_repetitions
                                      AND current_repetitions <= 0) AS new_count,
                   count(*) FILTER (WHERE current_repetitions < target_repetitions
                                      AND current_repetitions > 0) AS in_progress_count,
                   count(*) FILTER (WHERE current_repetitions >= target_repetitions) AS learned_count
            FROM word_info
            WHERE dictionary_id = ?
            """;

    private static final String ADDED_WITH_FROM_SQL = """
            SELECT count(*) FROM word_info
            WHERE dictionary_id = ? AND created_at >= ? AND created_at <= ?
            """;

    private static final String ADDED_FROM_START_SQL = """
            SELECT count(*) FROM word_info
            WHERE dictionary_id = ? AND created_at <= ?
            """;

    private static final String AT_START_SQL = """
            SELECT count(*) AS total,
                   count(*) FILTER (WHERE latest.status = 'NEW') AS new_count,
                   count(*) FILTER (WHERE latest.status = 'IN_PROGRESS') AS in_progress_count,
                   count(*) FILTER (WHERE latest.status = 'LEARNED') AS learned_count
            FROM (
                SELECT DISTINCT ON (e.word_info_id) e.status
                FROM word_info_status_event e
                JOIN word_info wi ON wi.id = e.word_info_id
                WHERE wi.dictionary_id = ? AND e.occurred_at <= ?
                ORDER BY e.word_info_id, e.occurred_at DESC, e.id DESC
            ) latest
            """;

    private static final String LEARNED_WORDS_WITH_FROM_SQL = """
            SELECT wi.id AS word_info_id,
                   wi.word_value AS word_value,
                   wi.part_of_speech AS part_of_speech,
                   e.occurred_at AS occurred_at,
                   t.translation AS translation
            FROM (
                SELECT DISTINCT ON (word_info_id) word_info_id, occurred_at
                FROM word_info_status_event
                WHERE status = 'LEARNED' AND occurred_at >= ? AND occurred_at <= ?
                ORDER BY word_info_id, occurred_at DESC, id DESC
            ) e
            JOIN word_info wi ON wi.id = e.word_info_id AND wi.dictionary_id = ?
            LEFT JOIN word_info_translation t ON t.word_info_id = wi.id
            ORDER BY lower(wi.word_value) ASC, wi.id ASC, t.position ASC
            """;

    private static final String LEARNED_WORDS_FROM_START_SQL = """
            SELECT wi.id AS word_info_id,
                   wi.word_value AS word_value,
                   wi.part_of_speech AS part_of_speech,
                   e.occurred_at AS occurred_at,
                   t.translation AS translation
            FROM (
                SELECT DISTINCT ON (word_info_id) word_info_id, occurred_at
                FROM word_info_status_event
                WHERE status = 'LEARNED' AND occurred_at <= ?
                ORDER BY word_info_id, occurred_at DESC, id DESC
            ) e
            JOIN word_info wi ON wi.id = e.word_info_id AND wi.dictionary_id = ?
            LEFT JOIN word_info_translation t ON t.word_info_id = wi.id
            ORDER BY lower(wi.word_value) ASC, wi.id ASC, t.position ASC
            """;

    private static final String WORD_IDS_SQL = "SELECT id FROM word_info WHERE dictionary_id = ?";

    private final JdbcTemplate jdbcTemplate;

    public JdbcFindWordProgress(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    @Override
    @Transactional(readOnly = true)
    public WordProgressSummary findProgress(WordProgressQuery query) {
        Objects.requireNonNull(query, "query must not be null");
        var dictionaryId = query.dictionaryId().value();

        var current = currentStats(dictionaryId);
        var atStart = query.from().map(from -> atStartStats(dictionaryId, from))
                .orElse(DictionaryStatsZero.EMPTY);
        var added = addedInPeriod(dictionaryId, query.from(), query.to());
        var learnedWords = learnedWords(dictionaryId, query.from(), query.to());

        return new WordProgressSummary(added, learnedWords, current, atStart);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<WordInfoId> findWordIds(DictionaryId dictionaryId) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        return jdbcTemplate.query(WORD_IDS_SQL,
                (rs, rowNum) -> new WordInfoId(rs.getObject("id", UUID.class)),
                dictionaryId.value())
                .stream()
                .collect(Collectors.toUnmodifiableSet());
    }

    private DictionaryStats currentStats(UUID dictionaryId) {
        return jdbcTemplate.queryForObject(CURRENT_STATS_SQL,
                (rs, rowNum) -> new DictionaryStats(
                        rs.getLong("total"),
                        rs.getLong("new_count"),
                        rs.getLong("in_progress_count"),
                        rs.getLong("learned_count")),
                dictionaryId);
    }

    private DictionaryStats atStartStats(UUID dictionaryId, Instant from) {
        return jdbcTemplate.queryForObject(AT_START_SQL,
                (rs, rowNum) -> new DictionaryStats(
                        rs.getLong("total"),
                        rs.getLong("new_count"),
                        rs.getLong("in_progress_count"),
                        rs.getLong("learned_count")),
                dictionaryId, timestamptz(from));
    }

    private long addedInPeriod(UUID dictionaryId, java.util.Optional<Instant> from, Instant to) {
        Long count = from
                .map(value -> jdbcTemplate.queryForObject(ADDED_WITH_FROM_SQL, Long.class,
                        dictionaryId, timestamptz(value), timestamptz(to)))
                .orElseGet(() -> jdbcTemplate.queryForObject(ADDED_FROM_START_SQL, Long.class,
                        dictionaryId, timestamptz(to)));
        return count == null ? 0L : count;
    }

    private List<WordProgressItem> learnedWords(UUID dictionaryId, java.util.Optional<Instant> from, Instant to) {
        List<LearnedRow> rows = from
                .map(value -> jdbcTemplate.query(LEARNED_WORDS_WITH_FROM_SQL,
                        (rs, rowNum) -> mapLearnedRow(rs), timestamptz(value), timestamptz(to), dictionaryId))
                .orElseGet(() -> jdbcTemplate.query(LEARNED_WORDS_FROM_START_SQL,
                        (rs, rowNum) -> mapLearnedRow(rs), timestamptz(to), dictionaryId));

        Map<UUID, LearnedWordBuilder> byWord = new LinkedHashMap<>();
        for (var row : rows) {
            var builder = byWord.computeIfAbsent(row.wordInfoId(),
                    ignored -> new LearnedWordBuilder(row.wordInfoId(), row.value(), row.partOfSpeech(),
                            row.lastLearnedAt()));
            if (row.translation() != null) {
                builder.translations.add(row.translation());
            }
        }
        List<WordProgressItem> result = new ArrayList<>();
        for (var builder : byWord.values()) {
            result.add(new WordProgressItem(new WordInfoId(builder.wordInfoId), builder.value, builder.translations,
                    builder.partOfSpeech, builder.lastLearnedAt));
        }
        return List.copyOf(result);
    }

    private static LearnedRow mapLearnedRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new LearnedRow(
                rs.getObject("word_info_id", UUID.class),
                rs.getString("word_value"),
                PartOfSpeech.valueOf(rs.getString("part_of_speech")),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                rs.getString("translation"));
    }

    private static OffsetDateTime timestamptz(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record LearnedRow(UUID wordInfoId, String value, PartOfSpeech partOfSpeech, Instant lastLearnedAt,
            String translation) {
    }

    private static final class LearnedWordBuilder {

        private final UUID wordInfoId;

        private final String value;

        private final PartOfSpeech partOfSpeech;

        private final Instant lastLearnedAt;

        private final List<String> translations = new ArrayList<>();

        private LearnedWordBuilder(UUID wordInfoId, String value, PartOfSpeech partOfSpeech, Instant lastLearnedAt) {
            this.wordInfoId = wordInfoId;
            this.value = value;
            this.partOfSpeech = partOfSpeech;
            this.lastLearnedAt = lastLearnedAt;
        }
    }

    /** Нулевой срез «было на начало периода» для «Всё время» (без SQL-среза). */
    private static final class DictionaryStatsZero {

        private static final DictionaryStats EMPTY = new DictionaryStats(0, 0, 0, 0);

        private DictionaryStatsZero() {
        }
    }
}
