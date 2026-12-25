package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.dictionary.api.word.WordInfoId.generate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WordInfoSpecificationsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private WordInfoSpecifications specs;

    @BeforeEach
    void setUp() {
        specs = new WordInfoSpecifications(
                Pattern.compile("[а-яА-ЯёЁ\\- ]+"),
                /* translationMinLength */ 1,
                /* translationMaxLength */ 100,
                /* minTranslations */ 1,
                /* maxTargetRepetitions */ 100);
    }

    private WordInfo wordInfo(List<String> translations, PartOfSpeech partOfSpeech, int target, int current) {
        return new WordInfo(generate(), new Word("apple"), translations, partOfSpeech, target, current, 0, TODAY);
    }

    private WordInfo validWordInfo() {
        return wordInfo(List.of("яблоко"), PartOfSpeech.NOUN, 10, 0);
    }

    @Test
    void validForCreationShouldPassForValidWordInfo() {
        assertThat(specs.validForCreation().isSatisfiedBy(validWordInfo())).isTrue();
    }

    @Test
    void shouldRejectNullTranslationsOnConstruction() {
        assertThatThrownBy(
                () -> new WordInfo(generate(), new Word("apple"), null, PartOfSpeech.NOUN, 10, 0, 0, TODAY))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectEmptyTranslations() {
        var wordInfo = wordInfo(List.of(), PartOfSpeech.NOUN, 10, 0);
        assertThat(specs.translationsNotEmpty().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectEnglishTranslation() {
        var wordInfo = wordInfo(List.of("hello"), PartOfSpeech.NOUN, 10, 0);
        assertThat(specs.translationsMatchPattern().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldAcceptTranslationWithHyphen() {
        var wordInfo = new WordInfo(generate(), new Word("half"), List.of("пол-"), PartOfSpeech.NOUN, 10, 0, 0,
                TODAY);
        assertThat(specs.translationsMatchPattern().isSatisfiedBy(wordInfo)).isTrue();
    }

    @Test
    void shouldRejectBlankTranslation() {
        var wordInfo = wordInfo(List.of("  "), PartOfSpeech.NOUN, 10, 0);
        assertThat(specs.eachTranslationNotBlank().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectTooLongTranslation() {
        var wordInfo = wordInfo(List.of("я".repeat(101)), PartOfSpeech.NOUN, 10, 0);
        assertThat(specs.eachTranslationLengthInRange().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectMissingPartOfSpeech() {
        var wordInfo = wordInfo(List.of("яблоко"), null, 10, 0);
        assertThat(specs.partOfSpeechNotNull().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectTargetRepetitionsExceedingMax() {
        var wordInfo = wordInfo(List.of("яблоко"), PartOfSpeech.NOUN, 200, 0);
        assertThat(specs.targetRepetitionsNotExceedingMax().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectZeroTargetRepetitions() {
        var wordInfo = wordInfo(List.of("яблоко"), PartOfSpeech.NOUN, 0, 0);
        assertThat(specs.targetRepetitionsPositive().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectNegativeCurrentRepetitions() {
        var wordInfo = wordInfo(List.of("яблоко"), PartOfSpeech.NOUN, 10, -1);
        assertThat(specs.currentRepetitionsNotNegative().isSatisfiedBy(wordInfo)).isFalse();
    }

    @Test
    void shouldRejectInvalidTranslationRegardlessOfPositionInList() {
        assertThat(specs.validForCreation().isSatisfiedBy(
                wordInfo(List.of("dog", "яблоко"), PartOfSpeech.NOUN, 10, 0))).isFalse();
        assertThat(specs.validForCreation().isSatisfiedBy(
                wordInfo(List.of("яблоко", "dog"), PartOfSpeech.NOUN, 10, 0))).isFalse();
    }

    @Test
    void shouldAcceptValidTranslationsInAnyOrder() {
        assertThat(specs.validForCreation().isSatisfiedBy(
                wordInfo(List.of("яблоко", "фрукт"), PartOfSpeech.NOUN, 10, 0))).isTrue();
        assertThat(specs.validForCreation().isSatisfiedBy(
                wordInfo(List.of("фрукт", "яблоко"), PartOfSpeech.NOUN, 10, 0))).isTrue();
    }

    @Test
    void constructorShouldExposeUnmodifiableOrderedList() {
        var word = new WordInfo(generate(), new Word("apple"), List.of("яблоко", "фрукт"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY);

        assertThat(word.getTranslations()).containsExactly("яблоко", "фрукт");
        assertThatThrownBy(() -> word.getTranslations().set(0, "груша"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> word.getTranslations().add("груша"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldRejectEmptyAndSingleTranslationByMinCount() {
        assertThat(specs.hasMinTranslations().isSatisfiedBy(wordInfo(List.of(), PartOfSpeech.NOUN, 10, 0)))
                .isFalse();
        assertThat(specs.validForCreation().isSatisfiedBy(
                wordInfo(List.of(), PartOfSpeech.NOUN, 10, 0))).isFalse();
        assertThat(specs.validForCreation().isSatisfiedBy(
                wordInfo(List.of("книга"), PartOfSpeech.NOUN, 10, 0))).isTrue();
    }

    @Test
    void shouldNotDeclareSeparateTranslationsNotNullPredicate() {
        assertThat(Arrays.stream(WordInfoSpecifications.class.getMethods())
                .map(Method::getName))
                .doesNotContain("translationsNotNull");
    }

    @Test
    void shouldNotDeclareNextReviewAtPredicate() {
        assertThat(Arrays.stream(WordInfoSpecifications.class.getMethods())
                .map(Method::getName))
                .noneMatch(name -> name.toLowerCase().contains("nextreview"));
    }

    @Test
    void shouldRejectNullNextReviewAtOnConstruction() {
        assertThatThrownBy(() -> new WordInfo(generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 0, 0, null))
                .isInstanceOf(NullPointerException.class);
    }
}
