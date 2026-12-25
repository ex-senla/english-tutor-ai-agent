package com.hydroyura.eta.dictionary.domain.dictionary;

import java.util.List;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.dictionary.WordAlreadyExistsException;
import com.hydroyura.eta.dictionary.domain.word.WordFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import com.hydroyura.eta.dictionary.domain.word.WordInfoFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfoSpecifications;
import com.hydroyura.eta.dictionary.domain.word.WordSpecifications;
import com.hydroyura.eta.dictionary.domain.word.exception.WordNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DictionaryTest {

    private WordFactory wordFactory;

    private WordInfoFactory wordInfoFactory;

    @BeforeEach
    void setUp() {
        wordFactory = new WordFactory(new WordSpecifications(
                Pattern.compile("[a-zA-Z'\\- ]+"), /* valueMinLength */ 1, /* valueMaxLength */ 50));
        wordInfoFactory = new WordInfoFactory(new WordInfoSpecifications(
                Pattern.compile("[а-яА-ЯёЁ\\- ]+"), /* translationMinLength */ 1,
                /* translationMaxLength */ 100, /* minTranslations */ 1,
                /* maxTargetRepetitions */ 100), /* defaultTargetRepetitions */ 10);
    }

    private WordInfo wordInfo(String value, String translation, PartOfSpeech partOfSpeech) {
        return wordInfoFactory.create(wordFactory.create(value), List.of(translation), partOfSpeech,
                LocalDate.of(2026, 3, 10));
    }

    @Test
    void shouldAddWord() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");
        var word = wordInfo("apple", "яблоко", PartOfSpeech.NOUN);

        dictionary.addWord(word);

        assertThat(dictionary.getWordInfos()).containsExactly(word);
    }

    @Test
    void shouldRejectDuplicateWordByValue() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");
        dictionary.addWord(wordInfo("apple", "яблоко", PartOfSpeech.NOUN));

        assertThatThrownBy(() -> dictionary.addWord(wordInfo("APPLE", "яблочко", PartOfSpeech.NOUN)))
                .isInstanceOf(WordAlreadyExistsException.class);
    }

    @Test
    void shouldRejectNullWord() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");

        assertThatThrownBy(() -> dictionary.addWord(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldUpdateTranslationsAndPosOfExistingWord() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");
        var word = wordInfo("apple", "яблоко", PartOfSpeech.NOUN);
        dictionary.addWord(word);

        dictionary.updateWord("APPLE", List.of("яблоко", "яблоня"), PartOfSpeech.EXPRESSION);

        assertThat(word.getTranslations()).containsExactly("яблоко", "яблоня");
        assertThat(word.getPartOfSpeech()).isEqualTo(PartOfSpeech.EXPRESSION);
    }

    @Test
    void shouldReplaceTranslationsInGivenOrderWithoutChangingCounters() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");
        var word = wordInfo("apple", "яблоко", PartOfSpeech.NOUN);
        dictionary.addWord(word);
        word.recordCorrectReview(LocalDate.of(2026, 3, 10));

        dictionary.updateWord("apple", List.of("здание", "дом"), PartOfSpeech.NOUN);

        assertThat(word.getTranslations()).containsExactly("здание", "дом");
        assertThat(word.getCurrentRepetitions()).isEqualTo(1);
    }

    @Test
    void shouldThrowWhenUpdatingMissingWord() {
        var dictionary = new Dictionary(DictionaryId.generate(), new HashSet<>(), "My Dictionary");

        assertThatThrownBy(() -> dictionary.updateWord("apple", List.of("яблоко"), PartOfSpeech.NOUN))
                .isInstanceOf(WordNotFoundException.class);
    }
}
