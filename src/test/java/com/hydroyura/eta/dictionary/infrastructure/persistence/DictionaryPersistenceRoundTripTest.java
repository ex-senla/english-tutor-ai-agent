package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.WordAlreadyExistsException;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DictionaryPersistenceRoundTripTest extends PostgresIntegrationTestBase {

    @Autowired
    private DictionaryRepository repository;

    @Test
    void shouldRoundTripDictionaryWithWords() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");
        var appleId = WordInfoId.generate();
        var runId = WordInfoId.generate();
        dictionary.addWord(restoreWord(appleId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, 3, 1, 0));
        dictionary.addWord(restoreWord(runId, "run", List.of("бежать", "бег"), PartOfSpeech.VERB, 2, 0, 2));

        repository.save(dictionary);
        assertPositionInvariant(appleId);
        assertPositionInvariant(runId);

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        assertThat(loaded.getName()).isEqualTo("My Dictionary");
        assertThat(loaded.getWordInfos()).hasSize(2);
        assertThat(loaded.getWordInfos())
                .extracting(w -> w.getWord().value())
                .containsExactlyInAnyOrder("apple", "run");

        var apple = wordById(loaded, appleId);
        assertThat(apple.getTranslations()).containsExactly("яблоко");
        assertThat(apple.getPartOfSpeech()).isEqualTo(PartOfSpeech.NOUN);
        assertThat(apple.getTargetRepetitions()).isEqualTo(3);
        assertThat(apple.getCurrentRepetitions()).isEqualTo(1);
        assertThat(apple.getResetCount()).isZero();
        assertThat(apple.getNextReviewAt()).isEqualTo(LocalDate.of(2026, 3, 10));

        var run = wordById(loaded, runId);
        assertThat(run.getTranslations()).containsExactly("бежать", "бег");
    }

    @Test
    void shouldPreserveTranslationOrderAcrossRoundTrip() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var wordId = WordInfoId.generate();
        dictionary.addWord(restoreWord(wordId, "book", List.of("книга", "том"), PartOfSpeech.NOUN, 2, 0, 0));

        repository.save(dictionary);
        assertPositionInvariant(wordId);

        clearSession();
        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        assertThat(wordById(loaded, wordId).getTranslations()).containsExactly("книга", "том");
    }

    @Test
    void shouldPersistChangedTranslationOrderAfterReload() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var wordId = WordInfoId.generate();
        dictionary.addWord(restoreWord(wordId, "house", List.of("книга", "том"), PartOfSpeech.NOUN, 2, 0, 0));
        repository.save(dictionary);

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        wordById(loaded, wordId).updateTranslations(List.of("здание", "дом"));
        repository.save(loaded);
        assertPositionInvariant(wordId);

        clearSession();
        var reloaded = repository.findById(dictionary.getId()).orElseThrow();
        assertThat(wordById(reloaded, wordId).getTranslations()).containsExactly("здание", "дом");
    }

    @Test
    void shouldPersistReorderedSameCompositionAfterReload() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var wordId = WordInfoId.generate();
        dictionary.addWord(restoreWord(wordId, "book", List.of("книга", "том"), PartOfSpeech.NOUN, 2, 0, 0));
        repository.save(dictionary);
        var pairsBefore = rows(wordId);

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        wordById(loaded, wordId).updateTranslations(List.of("том", "книга"));
        repository.save(loaded);
        assertPositionInvariant(wordId);

        assertThat(rows(wordId))
                .extracting(row -> (String) row.get("translation"))
                .containsExactly("том", "книга");
        assertThat(rows(wordId)).extracting(row -> row.get("translation"))
                .containsExactlyInAnyOrderElementsOf(pairsBefore.stream().map(row -> row.get("translation")).toList());
    }

    @Test
    void shouldShiftPositionsWhenRemovingFromMiddle() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var wordId = WordInfoId.generate();
        dictionary.addWord(restoreWord(wordId, "book", List.of("книга", "повесть", "том"),
                PartOfSpeech.NOUN, 2, 0, 0));
        repository.save(dictionary);
        assertPositionInvariant(wordId);

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        wordById(loaded, wordId).updateTranslations(List.of("книга", "том"));
        repository.save(loaded);
        assertPositionInvariant(wordId);

        clearSession();
        var reloaded = repository.findById(dictionary.getId()).orElseThrow();
        assertThat(wordById(reloaded, wordId).getTranslations()).containsExactly("книга", "том");
        assertThat(rows(wordId)).extracting(row -> row.get("position")).containsExactly(0, 1);
    }

    @Test
    void shouldKeepIndependentOrderForMultipleWords() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var firstId = WordInfoId.generate();
        var secondId = WordInfoId.generate();
        dictionary.addWord(restoreWord(firstId, "book", List.of("книга", "том"), PartOfSpeech.NOUN, 2, 0, 0));
        dictionary.addWord(restoreWord(secondId, "house", List.of("дом", "здание"), PartOfSpeech.NOUN, 2, 0, 0));
        repository.save(dictionary);

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        wordById(loaded, firstId).updateTranslations(List.of("том", "книга"));
        wordById(loaded, secondId).updateTranslations(List.of("здание", "дом"));
        repository.save(loaded);

        assertPositionInvariant(firstId);
        assertPositionInvariant(secondId);
        clearSession();
        var reloaded = repository.findById(dictionary.getId()).orElseThrow();
        assertThat(wordById(reloaded, firstId).getTranslations()).containsExactly("том", "книга");
        assertThat(wordById(reloaded, secondId).getTranslations()).containsExactly("здание", "дом");
    }

    @Test
    void shouldStoreDifferentCaseTranslationsAsSeparateRows() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var wordId = WordInfoId.generate();
        dictionary.addWord(restoreWord(wordId, "book", List.of("Книга", "книга"), PartOfSpeech.NOUN, 2, 0, 0));

        repository.save(dictionary);

        assertPositionInvariant(wordId);
        assertThat(rows(wordId)).extracting(row -> row.get("translation"))
                .containsExactly("Книга", "книга");
    }

    @Test
    void shouldRejectDuplicateWordCaseInsensitive() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        dictionary.addWord(restoreWord(WordInfoId.generate(), "apple", List.of("яблоко"),
                PartOfSpeech.NOUN, 2, 0, 0));

        assertThatThrownBy(() -> dictionary.addWord(
                restoreWord(WordInfoId.generate(), "Apple", List.of("яблоко"), PartOfSpeech.NOUN, 2, 0, 0)))
                .isInstanceOf(WordAlreadyExistsException.class);
    }

    @Test
    void shouldUpdateCountersWithoutDuplicatingWordsOnResave() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "Dict");
        var wordId = WordInfoId.generate();
        dictionary.addWord(restoreWord(wordId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, 2, 0, 0));
        repository.save(dictionary);

        var apple = dictionary.getWordInfos().iterator().next();
        apple.recordCorrectReview(LocalDate.of(2026, 3, 10));
        repository.save(dictionary);

        var loaded = repository.findById(dictionary.getId()).orElseThrow();
        assertThat(loaded.getWordInfos()).hasSize(1);
        assertThat(loaded.getWordInfos().iterator().next().getCurrentRepetitions()).isEqualTo(1);
        assertPositionInvariant(wordId);
    }

    private List<Map<String, Object>> rows(WordInfoId wordId) {
        return jdbcTemplate.queryForList(
                "SELECT translation, position FROM word_info_translation WHERE word_info_id = ? ORDER BY position",
                wordId.value());
    }

    private void assertPositionInvariant(WordInfoId wordId) {
        var positions = rows(wordId).stream()
                .map(row -> ((Number) row.get("position")).intValue())
                .toList();
        assertThat(positions)
                .as("position переводов слова %s должны быть уникальны и непрерывны 0..n-1", wordId.value())
                .containsExactlyElementsOf(IntStream.range(0, positions.size()).boxed().toList());
    }

    private static WordInfo wordById(Dictionary dictionary, WordInfoId wordId) {
        return dictionary.getWordInfos().stream()
                .filter(word -> word.getId().equals(wordId))
                .findFirst()
                .orElseThrow();
    }

    private WordInfo restoreWord(WordInfoId id, String value, List<String> translations, PartOfSpeech pos,
            int target, int current, int resetCount) {
        return WordInfo.restore(id, new Word(value), translations, pos, target, current, resetCount,
                LocalDate.of(2026, 3, 10));
    }
}
