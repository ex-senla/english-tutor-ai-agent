package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordCommand;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import com.hydroyura.eta.dictionary.domain.word.WordInfoFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfoSpecifications;
import com.hydroyura.eta.dictionary.domain.word.WordSpecifications;
import com.hydroyura.eta.dictionary.domain.word.WordStatusEventRepository;
import com.hydroyura.eta.dictionary.domain.word.exception.WordResetNotAllowedException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit-тесты записи событий журнала статусов в транзакционных Attempt (design D1/D8).
 */
class WordStatusEventWritingTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-10T23:30:00Z"), ZoneOffset.UTC);

    private DictionaryRepository repository;

    private WordStatusEventRepository events;

    private DictionaryId dictionaryId;

    private WordInfoFactory wordInfoFactory;

    private WordFactory wordFactory;

    @BeforeEach
    void setUp() {
        repository = mock(DictionaryRepository.class);
        events = mock(WordStatusEventRepository.class);
        dictionaryId = DictionaryId.generate();
        wordInfoFactory = new WordInfoFactory(new WordInfoSpecifications(
                Pattern.compile("[а-яА-ЯёЁ\\- ]+"), 1, 100, 1, 100), 10);
        wordFactory = new WordFactory(new WordSpecifications(
                Pattern.compile("[a-zA-Z'\\- ]+"), 2, 50));
    }

    @Test
    void addWordShouldAppendNewEventWithCreatedAtTimestamp() {
        var dictionary = dictionary();
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary));
        var attempt = new AddWordToDictionaryAttempt(repository, wordInfoFactory, wordFactory, events, CLOCK);
        var before = Instant.now();

        var wordInfoId = attempt.execute(new AddWordCommand(dictionaryId, "apple", List.of("яблоко"),
                PartOfSpeech.NOUN));

        var saved = dictionary.getWordInfos().iterator().next();
        assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
        assertThat(saved.getId()).isEqualTo(wordInfoId);
        verify(events, times(1)).append(wordInfoId, WordStatus.NEW, saved.getCreatedAt());
    }

    @Test
    void incrementChangingNewToInProgressShouldAppendEvent() {
        var word = word(3, 0);
        var dictionary = dictionary(word);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);
        var before = Instant.now();

        attempt.execute(dictionaryId, Set.of(word.getId()), Set.of());

        assertThat(word.getCurrentRepetitions()).isEqualTo(1);
        var captor = ArgumentCaptor.forClass(Instant.class);
        verify(events).append(eq(word.getId()), eq(WordStatus.IN_PROGRESS), captor.capture());
        assertThat(captor.getValue()).isBetween(before, Instant.now());
    }

    @Test
    void incrementChangingInProgressToLearnedShouldAppendLearnedEvent() {
        var word = word(3, 2);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(word)));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, Set.of(word.getId()), Set.of());

        verify(events, times(1)).append(eq(word.getId()), eq(WordStatus.LEARNED), any(Instant.class));
    }

    @Test
    void incrementWithoutStatusChangeShouldNotAppendEvent() {
        var inProgress = word(3, 1);
        var learned = word(3, 3);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(inProgress, learned)));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, Set.of(inProgress.getId(), learned.getId()), Set.of());

        assertThat(inProgress.getCurrentRepetitions()).isEqualTo(2);
        assertThat(learned.getCurrentRepetitions()).isEqualTo(4);
        verifyNoInteractions(events);
    }

    @Test
    void batchIncrementShouldShareSingleInstantForAllEvents() {
        var first = word(3, 0);
        var second = word(3, 0);
        var unchanged = word(3, 1);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(first, second, unchanged)));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, Set.of(first.getId(), second.getId(), unchanged.getId()), Set.of());

        var captor = ArgumentCaptor.forClass(Instant.class);
        verify(events, times(2)).append(any(WordInfoId.class), eq(WordStatus.IN_PROGRESS), captor.capture());
        assertThat(captor.getAllValues()).hasSize(2);
        assertThat(captor.getAllValues().get(0)).isEqualTo(captor.getAllValues().get(1));
    }

    @Test
    void incrementMissingWordShouldBeSkippedWithoutEvent() {
        var valid = word(3, 0);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(valid)));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, Set.of(valid.getId(), WordInfoId.generate()), Set.of());

        verify(events, times(1)).append(eq(valid.getId()), eq(WordStatus.IN_PROGRESS), any(Instant.class));
    }

    @Test
    void incrementEmptySetShouldNotAppendEvents() {
        var word = word(3, 1);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(word)));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, Set.of(), Set.of());

        assertThat(word.getCurrentRepetitions()).isEqualTo(1);
        verifyNoInteractions(events);
    }

    @Test
    void incorrectReviewShouldNotAppendEventAndResetOnlyDate() {
        var word = word(3, 1);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(word)));
        var attempt = new RecordWordReviewAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, Set.of(), Set.of(word.getId()));

        assertThat(word.getCurrentRepetitions()).isEqualTo(1);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY);
        verifyNoInteractions(events);
    }

    @Test
    void resetLearnedWordShouldAppendNewEvent() {
        var word = word(3, 3);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(word)));
        var attempt = new ResetWordLearningAttempt(repository, events, CLOCK);

        attempt.execute(dictionaryId, word.getId());

        assertThat(word.getStatus()).isEqualTo(WordStatus.NEW);
        verify(events, times(1)).append(eq(word.getId()), eq(WordStatus.NEW), any(Instant.class));
    }

    @Test
    void resetNotLearnedWordShouldThrowWithoutEvent() {
        var word = word(3, 1);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(word)));
        var attempt = new ResetWordLearningAttempt(repository, events, CLOCK);

        assertThatThrownBy(() -> attempt.execute(dictionaryId, word.getId()))
                .isInstanceOf(WordResetNotAllowedException.class);
        verifyNoInteractions(events);
    }

    @Test
    void updateWordShouldNotAppendEvent() {
        var word = word(3, 2);
        when(repository.findById(dictionaryId)).thenReturn(Optional.of(dictionary(word)));
        var attempt = new UpdateWordInDictionaryAttempt(repository);

        attempt.execute(new UpdateWordCommand(dictionaryId, "apple", List.of("груша"), PartOfSpeech.NOUN));

        verifyNoInteractions(events);
    }

    @Test
    void createdAtShouldStayImmutableOnWordMutations() {
        var word = word(3, 3);

        word.recordCorrectReview(TODAY);
        word.resetLearning(TODAY);
        word.updateTranslations(List.of("груша"));
        word.setPartOfSpeech(PartOfSpeech.VERB);

        assertThat(word.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    private Dictionary dictionary(WordInfo... words) {
        return new Dictionary(dictionaryId, new HashSet<>(Set.of(words)), "Dict");
    }

    private static WordInfo word(int target, int current) {
        return WordInfo.restore(WordInfoId.generate(), new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                target, current, 0, TODAY, CREATED_AT);
    }
}
