package com.hydroyura.eta.dictionary.domain.word;

import java.time.LocalDate;
import java.util.List;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WordInfoFactoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private WordInfoFactory factory;

    @BeforeEach
    void setUp() {
        var specs = new WordInfoSpecifications(
                Pattern.compile("[а-яА-ЯёЁ\\- ]+"),
                /* translationMinLength */ 1,
                /* translationMaxLength */ 100,
                /* minTranslations */ 1,
                /* maxTargetRepetitions */ 100);
        factory = new WordInfoFactory(specs, /* defaultTargetRepetitions */ 10);
    }

    @Test
    void shouldCreateValidWordInfo() {
        var wordInfo = factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN, TODAY);

        assertThat(wordInfo.getId()).isNotNull();
        assertThat(wordInfo.getWord().value()).isEqualTo("apple");
        assertThat(wordInfo.getTranslations()).containsExactly("яблоко");
        assertThat(wordInfo.getPartOfSpeech()).isEqualTo(PartOfSpeech.NOUN);
        assertThat(wordInfo.getTargetRepetitions()).isEqualTo(10); // default from config
        assertThat(wordInfo.getCurrentRepetitions()).isEqualTo(0);
        assertThat(wordInfo.getResetCount()).isEqualTo(0);
        assertThat(wordInfo.getNextReviewAt()).isEqualTo(TODAY);
        assertThat(wordInfo.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldCreateWordInfoWithCustomTargetRepetitions() {
        var wordInfo = factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN, 20, TODAY);

        assertThat(wordInfo.getTargetRepetitions()).isEqualTo(20);
        assertThat(wordInfo.getResetCount()).isEqualTo(0);
        assertThat(wordInfo.getNextReviewAt()).isEqualTo(TODAY);
    }

    @Test
    void shouldRejectNullToday() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN,
                (LocalDate) null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectEmptyTranslations() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of(), PartOfSpeech.NOUN, TODAY))
                .isInstanceOf(WordValidationException.class);
    }

    @Test
    void shouldRejectEnglishTranslation() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of("hello"), PartOfSpeech.NOUN, TODAY))
                .isInstanceOf(WordValidationException.class);
    }

    @Test
    void shouldRejectNullPartOfSpeech() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of("яблоко"), null, TODAY))
                .isInstanceOf(WordValidationException.class);
    }

    @Test
    void shouldRejectTargetRepetitionsExceedingMax() {
        assertThatThrownBy(() -> factory.create(new Word("apple"), List.of("яблоко"), PartOfSpeech.NOUN, 200, TODAY))
                .isInstanceOf(WordValidationException.class);
    }
}
