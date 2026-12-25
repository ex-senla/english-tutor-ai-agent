package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.RecordWordReview;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.word.ReviewSchedule;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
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
 * Интеграционные проверки записи результатов повторения на PostgreSQL (issue #102, design D5):
 * верный/неверный исход, пересечение, чужие слова, одна транзакция и optimistic-retry.
 */
class RecordWordReviewIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private DictionaryRepository dictionaryRepository;

    @Autowired
    private RecordWordReview recordWordReview;

    @Autowired
    private Clock dictionaryClock;

    @Test
    void shouldApplyCorrectAndIncorrectOutcomesAndLeaveOtherWordsUnchanged() {
        var today = ReviewSchedule.today(dictionaryClock);
        var dictionaryId = DictionaryId.generate();
        var dictionary = new Dictionary(dictionaryId, new HashSet<>(), "Dict");
        var correct = word("travel", 0, today);
        var incorrect = word("run", 2, today.minusDays(1));
        var untouched = word("book", 3, today.minusDays(2));
        dictionary.addWord(correct);
        dictionary.addWord(incorrect);
        dictionary.addWord(untouched);
        dictionaryRepository.save(dictionary);

        recordWordReview.execute(dictionaryId, Set.of(correct.getId()), Set.of(incorrect.getId()));

        var loaded = dictionaryRepository.findById(dictionaryId).orElseThrow();
        var savedCorrect = wordById(loaded, correct.getId());
        var savedIncorrect = wordById(loaded, incorrect.getId());
        var savedUntouched = wordById(loaded, untouched.getId());
        assertThat(savedCorrect.getCurrentRepetitions()).isEqualTo(1);
        assertThat(savedCorrect.getNextReviewAt()).isEqualTo(today.plusDays(1));
        assertThat(savedIncorrect.getCurrentRepetitions()).isEqualTo(2);
        assertThat(savedIncorrect.getNextReviewAt()).isEqualTo(today);
        assertThat(savedUntouched.getCurrentRepetitions()).isEqualTo(3);
        assertThat(savedUntouched.getNextReviewAt()).isEqualTo(today.minusDays(2));
    }

    @Test
    void shouldTreatOverlapAsCorrectOutcome() {
        var today = ReviewSchedule.today(dictionaryClock);
        var dictionaryId = DictionaryId.generate();
        var dictionary = new Dictionary(dictionaryId, new HashSet<>(), "Dict");
        var word = word("apple", 1, today.minusDays(1));
        dictionary.addWord(word);
        dictionaryRepository.save(dictionary);

        recordWordReview.execute(dictionaryId, Set.of(word.getId()), Set.of(word.getId()));

        var saved = wordById(dictionaryRepository.findById(dictionaryId).orElseThrow(), word.getId());
        assertThat(saved.getCurrentRepetitions()).isEqualTo(2);
        assertThat(saved.getNextReviewAt()).isEqualTo(today.plusDays(3));
    }

    @Test
    void concurrentReviewsShouldNotLoseUpdates() throws Exception {
        var today = ReviewSchedule.today(dictionaryClock);
        var dictionaryId = DictionaryId.generate();
        var dictionary = new Dictionary(dictionaryId, new HashSet<>(), "Dict");
        var word = word("apple", 0, today);
        dictionary.addWord(word);
        dictionaryRepository.save(dictionary);

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> review = () -> {
                start.await();
                recordWordReview.execute(dictionaryId, Set.of(word.getId()), Set.of());
                return null;
            };
            var first = executor.submit(review);
            var second = executor.submit(review);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        var repetitions = jdbcTemplate.queryForObject(
                "SELECT current_repetitions FROM word_info WHERE id = ?", Integer.class, word.getId().value());
        var nextReview = jdbcTemplate.queryForObject(
                "SELECT next_review_at FROM word_info WHERE id = ?", LocalDate.class, word.getId().value());
        assertThat(repetitions).isEqualTo(2);
        assertThat(nextReview).isEqualTo(today.plusDays(3));
    }

    private static WordInfo wordById(Dictionary dictionary, WordInfoId id) {
        return dictionary.getWordInfos().stream()
                .filter(word -> word.getId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private static WordInfo word(String value, int currentRepetitions, LocalDate nextReviewAt) {
        return WordInfo.restore(WordInfoId.generate(), new Word(value), List.of("перевод"),
                PartOfSpeech.NOUN, 10, currentRepetitions, 0, nextReviewAt);
    }
}
