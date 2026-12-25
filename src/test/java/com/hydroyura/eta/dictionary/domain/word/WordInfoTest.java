package com.hydroyura.eta.dictionary.domain.word;

import java.util.ArrayList;
import java.util.List;
import java.time.Instant;
import java.time.LocalDate;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.word.exception.WordResetNotAllowedException;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.dictionary.api.word.WordInfoId.generate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WordInfoTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private WordInfoSpecifications specs;

    private WordInfoFactory factory;

    @BeforeEach
    void setUp() {
        specs = new WordInfoSpecifications(
                Pattern.compile("[а-яА-ЯёЁ\\- ]+"),
                /* translationMinLength */ 1,
                /* translationMaxLength */ 100,
                /* minTranslations */ 1,
                /* maxTargetRepetitions */ 100);
        factory = new WordInfoFactory(specs, /* defaultTargetRepetitions */ 10);
    }

    private WordInfo validWordInfo() {
        return factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN, TODAY);
    }

    private WordInfo restoredWordInfo(Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount) {
        return WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                targetRepetitions, currentRepetitions, resetCount, TODAY);
    }

    @Test
    void shouldReturnNewStatusWhenRepetitionsAreZero() {
        var word = validWordInfo();
        assertThat(word.getStatus()).isEqualTo(WordStatus.NEW);
    }

    @Test
    void shouldReturnInProgressWhenRepetitionsGreaterThanZero() {
        var word = restoredWordInfo(10, 5, 0);
        assertThat(word.getStatus()).isEqualTo(WordStatus.IN_PROGRESS);
    }

    @Test
    void shouldReturnLearnedWhenRepetitionsEqualToTarget() {
        var word = restoredWordInfo(10, 10, 0);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
    }

    @Test
    void shouldReturnLearnedWhenRepetitionsGreaterThanTarget() {
        var word = restoredWordInfo(10, 15, 0);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
    }

    @Test
    void shouldReturnNewWhenRepetitionsAreNull() {
        var word = restoredWordInfo(null, null, 0);
        assertThat(word.getStatus()).isEqualTo(WordStatus.NEW);
    }

    @Test
    void shouldSetPartOfSpeech() {
        var word = validWordInfo();
        word.setPartOfSpeech(PartOfSpeech.ADJECTIVE);
        assertThat(word.getPartOfSpeech()).isEqualTo(PartOfSpeech.ADJECTIVE);
    }

    @Test
    void shouldNotSetNullPartOfSpeech() {
        var word = validWordInfo();
        assertThatThrownBy(() -> word.setPartOfSpeech(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldHaveTodayDateOnFactoryCreation() {
        assertThat(validWordInfo().getNextReviewAt()).isEqualTo(TODAY);
    }

    @Test
    void shouldScheduleByLadderOnCorrectReview() {
        var word = restoredWordInfo(10, 0, 0);
        word.recordCorrectReview(TODAY);
        assertThat(word.getCurrentRepetitions()).isEqualTo(1);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(1));
        assertThat(word.getStatus()).isEqualTo(WordStatus.IN_PROGRESS);

        word.recordCorrectReview(TODAY);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(3));

        word.recordCorrectReview(TODAY);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(7));

        word.recordCorrectReview(TODAY);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(14));

        word.recordCorrectReview(TODAY);
        assertThat(word.getCurrentRepetitions()).isEqualTo(5);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(30));

        word.recordCorrectReview(TODAY);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(30));
    }

    @Test
    void shouldKeepLearnedWordInScheduleAfterCorrectReview() {
        var word = restoredWordInfo(10, 9, 0);
        word.recordCorrectReview(TODAY);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.plusDays(30));

        var later = TODAY.plusDays(30);
        word.recordCorrectReview(later);
        assertThat(word.getCurrentRepetitions()).isEqualTo(11);
        assertThat(word.getNextReviewAt()).isEqualTo(later.plusDays(30));
    }

    @Test
    void shouldResetDateToTodayOnIncorrectReviewWithoutIncrement() {
        var word = WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                10, 5, 0, TODAY);
        word.recordIncorrectReview(TODAY);
        assertThat(word.getCurrentRepetitions()).isEqualTo(5);
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY);
        assertThat(word.getStatus()).isEqualTo(WordStatus.IN_PROGRESS);

        var otherDay = LocalDate.of(2026, 3, 15);
        word.recordIncorrectReview(otherDay);
        assertThat(word.getNextReviewAt()).isEqualTo(otherDay);
    }

    @Test
    void shouldNotChangeStatusOnIncorrectReviewForLearnedWord() {
        var word = restoredWordInfo(10, 10, 0);
        word.recordIncorrectReview(TODAY);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
        assertThat(word.getCurrentRepetitions()).isEqualTo(10);
    }

    @Test
    void shouldRejectNullTodayOnReviewRecording() {
        var word = restoredWordInfo(10, 5, 0);
        var before = word.getNextReviewAt();
        assertThatThrownBy(() -> word.recordCorrectReview(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> word.recordIncorrectReview(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(word.getCurrentRepetitions()).isEqualTo(5);
        assertThat(word.getNextReviewAt()).isEqualTo(before);
    }

    @Test
    void shouldStayLearnedWhenIncrementingBeyondTarget() {
        var word = restoredWordInfo(10, 10, 0);
        word.recordCorrectReview(TODAY);
        assertThat(word.getCurrentRepetitions()).isEqualTo(11);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
    }

    @Test
    void shouldResetLearnedWord() {
        var word = restoredWordInfo(10, 10, 1);
        var later = LocalDate.of(2026, 4, 1);
        word.resetLearning(later);
        assertThat(word.getCurrentRepetitions()).isZero();
        assertThat(word.getResetCount()).isEqualTo(2);
        assertThat(word.getNextReviewAt()).isEqualTo(later);
        assertThat(word.getStatus()).isEqualTo(WordStatus.NEW);
    }

    @Test
    void shouldRejectResetForNewWordWithoutMutationIncludingDate() {
        var word = WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                10, 0, 0, TODAY.minusDays(3));
        assertThatThrownBy(() -> word.resetLearning(TODAY))
                .isInstanceOf(WordResetNotAllowedException.class);
        assertThat(word.getCurrentRepetitions()).isZero();
        assertThat(word.getResetCount()).isZero();
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.minusDays(3));
    }

    @Test
    void shouldRejectResetForInProgressWordWithoutMutationIncludingDate() {
        var word = WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                10, 5, 0, TODAY.minusDays(3));
        assertThatThrownBy(() -> word.resetLearning(TODAY))
                .isInstanceOf(WordResetNotAllowedException.class);
        assertThat(word.getCurrentRepetitions()).isEqualTo(5);
        assertThat(word.getResetCount()).isZero();
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.minusDays(3));
    }

    @Test
    void shouldNotChangeScheduleOnUpdateTranslations() {
        var word = WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                10, 5, 1, TODAY.minusDays(2));
        word.updateTranslations(List.of("дом", "здание"));
        assertThat(word.getNextReviewAt()).isEqualTo(TODAY.minusDays(2));
        assertThat(word.getCurrentRepetitions()).isEqualTo(5);
        assertThat(word.getResetCount()).isEqualTo(1);
    }

    @Test
    void shouldRejectNullNextReviewAtOnAllCreationPaths() {
        assertThatThrownBy(() -> new WordInfo(generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 0, 0, (LocalDate) null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 0, 0, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                (LocalDate) null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectTranslationMutationForFactoryCreatedWord() {
        var word = validWordInfo();
        assertThatThrownBy(() -> word.getTranslations().add("груша"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().remove("яблоко"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().set(0, "груша"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldRejectTranslationMutationForRestoredWord() {
        var word = restoredWordInfo(10, 0, 0);
        assertThatThrownBy(() -> word.getTranslations().add("груша"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().remove("яблоко"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().set(0, "груша"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldNotReflectMutationOfSourceTranslationsAfterFactoryCreation() {
        var translations = new ArrayList<>(List.of("яблоко"));
        var word = factory.create(new Word("apple"), translations, PartOfSpeech.NOUN, TODAY);
        translations.add("груша");
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldNotReflectMutationOfSourceTranslationsAfterRestore() {
        var translations = new ArrayList<>(List.of("яблоко"));
        var word = WordInfo.restore(generate(), new Word("apple"), translations, PartOfSpeech.NOUN,
                10, 0, 0, TODAY);
        translations.add("груша");
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldPreserveOrderFromFactory() {
        var word = factory.create(new Word("book"), List.of("книга", "том"), PartOfSpeech.NOUN, TODAY);

        assertThat(word.getTranslations()).containsExactly("книга", "том");
    }

    @Test
    void shouldPreserveOrderFromRestore() {
        var word = WordInfo.restore(generate(), new Word("book"), List.of("книга", "том"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY);

        assertThat(word.getTranslations()).containsExactly("книга", "том");
    }

    @Test
    void shouldPreserveOrderOnUpdateTranslations() {
        var word = validWordInfo();

        word.updateTranslations(List.of("дом", "здание"));

        assertThat(word.getTranslations()).containsExactly("дом", "здание");
    }

    @Test
    void shouldNotReflectMutationOfSourceListOnUpdateTranslations() {
        var word = validWordInfo();
        var source = new ArrayList<>(List.of("дом", "здание"));

        word.updateTranslations(source);
        source.clear();
        source.add("улица");

        assertThat(word.getTranslations()).containsExactly("дом", "здание");
    }

    @Test
    void shouldDeduplicateKeepingFirstOccurrenceOnCreate() {
        var word = factory.create(new Word("dog"), List.of("собака", "пёс", "собака"), PartOfSpeech.NOUN, TODAY);
        assertThat(word.getTranslations()).containsExactly("собака", "пёс");

        var restored = WordInfo.restore(generate(), new Word("book"), List.of("книга", "том", "книга"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY);
        assertThat(restored.getTranslations()).containsExactly("книга", "том");
    }

    @Test
    void shouldDeduplicateKeepingFirstOccurrenceOnUpdateTranslations() {
        var word = validWordInfo();

        word.updateTranslations(List.of("дом", "дом", "здание"));

        assertThat(word.getTranslations()).containsExactly("дом", "здание");
    }

    @Test
    void shouldPreserveCaseAndTreatDifferentCaseAsDifferentTranslations() {
        var word = factory.create(new Word("book"), List.of("Книга", "том"), PartOfSpeech.NOUN, TODAY);
        assertThat(word.getTranslations()).containsExactly("Книга", "том");

        var twoCases = factory.create(new Word("book"), List.of("Книга", "книга"), PartOfSpeech.NOUN, TODAY);
        assertThat(twoCases.getTranslations()).containsExactly("Книга", "книга");
    }

    @Test
    void shouldPreserveLongTranslationListOrder() {
        var translations = List.of("один", "два", "три", "четыре", "пять", "шесть",
                "семь", "восемь", "девять", "десять");

        var word = WordInfo.restore(generate(), new Word("ten"), translations, PartOfSpeech.NOUN, 10, 0, 0, TODAY);

        assertThat(word.getTranslations()).containsExactlyElementsOf(translations);
    }

    @Test
    void shouldRejectNullTranslationsOnCreateAndRestore() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), null, PartOfSpeech.NOUN, TODAY))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WordInfo.restore(generate(), new Word("apple"), null,
                PartOfSpeech.NOUN, 10, 0, 0, TODAY))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectNullElementInTranslations() {
        var withNull = new ArrayList<String>();
        withNull.add("яблоко");
        withNull.add(null);

        assertThatThrownBy(() -> factory.create(new Word("apple"), withNull, PartOfSpeech.NOUN, TODAY))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WordInfo.restore(generate(), new Word("apple"), withNull,
                PartOfSpeech.NOUN, 10, 0, 0, TODAY))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectNullOnUpdateTranslationsWithoutMutation() {
        var word = validWordInfo();

        assertThatThrownBy(() -> word.updateTranslations(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldAcceptEmptyTranslationsOnRestoreButFailValidation() {
        var word = WordInfo.restore(generate(), new Word("apple"), List.of(), PartOfSpeech.NOUN, 10, 0, 0, TODAY);

        assertThat(word.getTranslations()).isEmpty();
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isFalse();
    }

    @Test
    void shouldPreserveValidStateAfterPartOfSpeechMutation() {
        var word = validWordInfo();
        word.setPartOfSpeech(PartOfSpeech.ADJECTIVE);
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }

    @Test
    void shouldPreserveValidStateAfterRejectedNullPartOfSpeech() {
        var word = validWordInfo();
        assertThatThrownBy(() -> word.setPartOfSpeech(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }

    @Test
    void shouldPreserveValidStateAfterRecordCorrectAndIncorrectReview() {
        var word = restoredWordInfo(10, 9, 0);
        word.recordCorrectReview(TODAY);
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();

        var other = restoredWordInfo(10, 3, 0);
        other.recordIncorrectReview(TODAY);
        assertThat(specs.validForCreation().isSatisfiedBy(other)).isTrue();
        assertThat(other.getNextReviewAt()).isNotNull();
    }

    @Test
    void shouldPreserveValidStateAfterResetLearning() {
        var word = restoredWordInfo(10, 10, 1);
        word.resetLearning(TODAY);
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }

    @Test
    void shouldPreserveValidStateAfterRejectedResetLearning() {
        var word = restoredWordInfo(10, 0, 0);
        assertThatThrownBy(() -> word.resetLearning(TODAY))
                .isInstanceOf(WordResetNotAllowedException.class);
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }

    @Test
    void shouldAssignCreatedAtOnFactoryCreate() {
        var before = Instant.now();
        var word = validWordInfo();
        var after = Instant.now();

        assertThat(word.getCreatedAt()).isNotNull().isBetween(before, after);
    }

    @Test
    void shouldAcceptExplicitCreatedAtOnFactoryCreateAndRestore() {
        var explicit = Instant.parse("2026-01-01T10:00:00Z");

        var created = factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN, TODAY, explicit);
        var restored = WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY, explicit);

        assertThat(created.getCreatedAt()).isEqualTo(explicit);
        assertThat(restored.getCreatedAt()).isEqualTo(explicit);
    }

    @Test
    void shouldRejectNullCreatedAtOnCreateAndRestore() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, TODAY, (Instant) null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldKeepCreatedAtOnAllMutations() {
        var explicit = Instant.parse("2026-01-01T10:00:00Z");
        var word = WordInfo.restore(generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 10, 0, TODAY, explicit);

        word.recordCorrectReview(TODAY);
        word.resetLearning(TODAY);
        word.updateTranslations(List.of("груша"));
        word.setPartOfSpeech(PartOfSpeech.VERB);

        assertThat(word.getCreatedAt()).isEqualTo(explicit);
    }
}
