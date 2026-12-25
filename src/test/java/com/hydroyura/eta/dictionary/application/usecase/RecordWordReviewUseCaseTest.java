package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import com.hydroyura.eta.dictionary.domain.word.WordStatusEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class RecordWordReviewUseCaseTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-10T23:30:00Z"), ZoneOffset.UTC);

    private StubDictionaryRepository repository;

    private RecordWordReviewUseCase useCase;

    @BeforeEach
    void setUp() {
        repository = new StubDictionaryRepository();
        useCase = new RecordWordReviewUseCase(
                new RecordWordReviewAttempt(repository, mock(WordStatusEventRepository.class), CLOCK));
    }

    @Test
    void shouldRecordCorrectAndIncorrectResultsInOneCall() {
        var dictId = DictionaryId.generate();
        var correct = word("apple", 0, TODAY);
        var incorrect = word("run", 2, TODAY.minusDays(1));
        var untouched = word("book", 3, TODAY.minusDays(2));
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(correct, incorrect, untouched)), "Dict"));

        useCase.execute(dictId, Set.of(correct.getId()), Set.of(incorrect.getId()));

        var saved = repository.findById(dictId).orElseThrow().getWordInfos();
        var savedCorrect = wordById(saved, correct.getId());
        var savedIncorrect = wordById(saved, incorrect.getId());
        var savedUntouched = wordById(saved, untouched.getId());
        assertThat(savedCorrect.getCurrentRepetitions()).isEqualTo(1);
        assertThat(savedCorrect.getNextReviewAt()).isEqualTo(TODAY.plusDays(1));
        assertThat(savedIncorrect.getCurrentRepetitions()).isEqualTo(2);
        assertThat(savedIncorrect.getNextReviewAt()).isEqualTo(TODAY);
        assertThat(savedUntouched.getCurrentRepetitions()).isEqualTo(3);
        assertThat(savedUntouched.getNextReviewAt()).isEqualTo(TODAY.minusDays(2));
    }

    @Test
    void shouldTreatIntersectionAsCorrectOutcomeOnly() {
        var dictId = DictionaryId.generate();
        var word = word("apple", 1, TODAY.minusDays(1));
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(word)), "Dict"));

        useCase.execute(dictId, Set.of(word.getId()), Set.of(word.getId()));

        var saved = repository.findById(dictId).orElseThrow().getWordInfos().iterator().next();
        assertThat(saved.getCurrentRepetitions()).isEqualTo(2);
        assertThat(saved.getNextReviewAt()).isEqualTo(TODAY.plusDays(3));
    }

    @Test
    void shouldSkipMissingWordsAndDoNothingForEmptySets() {
        var dictId = DictionaryId.generate();
        var apple = word("apple", 5, TODAY);
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(apple)), "Dict"));

        useCase.execute(dictId, Set.of(apple.getId(), WordInfoId.generate()), Set.of(WordInfoId.generate()));

        var saved = repository.findById(dictId).orElseThrow().getWordInfos().stream().findFirst().orElseThrow();
        assertThat(saved.getCurrentRepetitions()).isEqualTo(6);

        var savesBeforeEmpty = repository.saves;
        useCase.execute(dictId, Set.of(), Set.of());
        assertThat(repository.saves).isEqualTo(savesBeforeEmpty);
    }

    @Test
    void shouldThrowWhenDictionaryNotFound() {
        assertThatThrownBy(() -> useCase.execute(DictionaryId.generate(), Set.of(), Set.of()))
                .isInstanceOf(DictionaryNotFoundException.class);
    }

    private static WordInfo wordById(Set<WordInfo> words, WordInfoId id) {
        return words.stream().filter(word -> word.getId().equals(id)).findFirst().orElseThrow();
    }

    private static WordInfo word(String value, int currentRepetitions, LocalDate nextReviewAt) {
        return WordInfo.restore(WordInfoId.generate(), new Word(value), List.of("перевод"), PartOfSpeech.NOUN,
                10, currentRepetitions, 0, nextReviewAt);
    }

    static class StubDictionaryRepository implements DictionaryRepository {

        private final Map<DictionaryId, Dictionary> store = new HashMap<>();

        private int saves;

        @Override
        public Dictionary save(Dictionary dictionary) {
            saves++;
            store.put(dictionary.getId(), dictionary);
            return dictionary;
        }

        @Override
        public Optional<Dictionary> findById(DictionaryId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<WordInfo> findDueWords(DictionaryId dictionaryId, LocalDate dueDate) {
            throw new UnsupportedOperationException("not used");
        }
    }
}
