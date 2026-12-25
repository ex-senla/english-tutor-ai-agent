package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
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

class FindDueWordsServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private StubDictionaryRepository repository;

    private FindDueWords service;

    @BeforeEach
    void setUp() {
        repository = new StubDictionaryRepository();
        service = new FindDueWordsService(repository);
    }

    @Test
    void shouldFilterByDueDateInclusive() {
        var dictId = DictionaryId.generate();
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(
                word("past", List.of("прошлое"), TODAY.minusDays(2)),
                word("today", List.of("сегодня"), TODAY),
                word("future", List.of("будущее"), TODAY.plusDays(1)))), "Dict"));

        var due = service.execute(dictId, TODAY);

        assertThat(due.total()).isEqualTo(2);
        assertThat(due.words()).extracting(w -> w.value()).containsExactly("past", "today");
    }

    @Test
    void shouldOrderByDateThenCaseInsensitiveValueWithTieBreak() {
        var dictId = DictionaryId.generate();
        var lowerApple = word("apple", List.of("яблоко"), TODAY);
        var upperApple = word("Apple", List.of("яблоко"), TODAY);
        var boat = word("boat", List.of("лодка"), TODAY);
        var overdue = word("travel", List.of("путешествие"), TODAY.minusDays(1));
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(lowerApple, upperApple, boat, overdue)), "Dict"));

        var due = service.execute(dictId, TODAY);

        assertThat(due.words()).extracting(w -> w.value())
                .containsExactly("travel", "Apple", "apple", "boat");
        assertThat(due.total()).isEqualTo(4);
    }

    @Test
    void shouldReturnEmptyWhenNoWordsAreDue() {
        var dictId = DictionaryId.generate();
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(
                word("future", List.of("будущее"), TODAY.plusDays(2)))), "Dict"));

        var due = service.execute(dictId, TODAY);

        assertThat(due.words()).isEmpty();
        assertThat(due.total()).isZero();
    }

    @Test
    void shouldNotIncludeWordsOfAnotherDictionary() {
        var first = DictionaryId.generate();
        var second = DictionaryId.generate();
        repository.save(new Dictionary(first, new HashSet<>(Set.of(
                word("apple", List.of("яблоко"), TODAY))), "First"));
        repository.save(new Dictionary(second, new HashSet<>(Set.of(
                word("book", List.of("книга"), TODAY))), "Second"));

        var due = service.execute(first, TODAY);

        assertThat(due.words()).extracting(w -> w.value()).containsExactly("apple");
    }

    @Test
    void shouldThrowForUnknownDictionary() {
        assertThatThrownBy(() -> service.execute(DictionaryId.generate(), TODAY))
                .isInstanceOf(DictionaryNotFoundException.class);
    }

    @Test
    void shouldMapProjectionWithTranslationsOrderAndDate() {
        var dictId = DictionaryId.generate();
        var word = word("book", List.of("книга", "том"), TODAY.minusDays(1));
        repository.save(new Dictionary(dictId, new HashSet<>(Set.of(word)), "Dict"));

        var due = service.execute(dictId, TODAY);

        assertThat(due.words()).singleElement().satisfies(projection -> {
            assertThat(projection.id()).isEqualTo(word.getId());
            assertThat(projection.value()).isEqualTo("book");
            assertThat(projection.translations()).containsExactly("книга", "том");
            assertThat(projection.partOfSpeech()).isEqualTo(PartOfSpeech.NOUN);
            assertThat(projection.nextReviewAt()).isEqualTo(TODAY.minusDays(1));
        });
    }

    private static WordInfo word(String value, List<String> translations, LocalDate nextReviewAt) {
        return WordInfo.restore(WordInfoId.generate(), new Word(value), translations, PartOfSpeech.NOUN,
                10, 0, 0, nextReviewAt);
    }

    static class StubDictionaryRepository implements DictionaryRepository {

        private final Map<DictionaryId, Dictionary> store = new HashMap<>();

        @Override
        public Dictionary save(Dictionary dictionary) {
            store.put(dictionary.getId(), dictionary);
            return dictionary;
        }

        @Override
        public Optional<Dictionary> findById(DictionaryId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<WordInfo> findDueWords(DictionaryId dictionaryId, LocalDate dueDate) {
            var dictionary = findById(dictionaryId)
                    .orElseThrow(() -> new DictionaryNotFoundException(dictionaryId));
            var words = new ArrayList<>(dictionary.getWordInfos().stream()
                    .filter(word -> !word.getNextReviewAt().isAfter(dueDate))
                    .toList());
            words.sort(Comparator.comparing(WordInfo::getNextReviewAt)
                    .thenComparing(word -> word.getWord().value(), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(word -> word.getWord().value())
                    .thenComparing(word -> word.getId().value()));
            return words;
        }
    }
}
