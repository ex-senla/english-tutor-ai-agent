package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.word.exception.WordResetNotAllowedException;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.dictionary.api.word.WordInfoId.generate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WordInfoTest {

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
        return factory.create(new Word("apple"), Set.of("яблоко"), PartOfSpeech.NOUN);
    }

    private WordInfo restoredWordInfo(Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount) {
        return WordInfo.restore(generate(), new Word("apple"), Set.of("яблоко"), PartOfSpeech.NOUN,
                targetRepetitions, currentRepetitions, resetCount);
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
    void shouldIncrementRepetitionFromNewToInProgress() {
        var word = restoredWordInfo(10, 0, 0);
        word.incrementRepetition();
        assertThat(word.getCurrentRepetitions()).isEqualTo(1);
        assertThat(word.getStatus()).isEqualTo(WordStatus.IN_PROGRESS);
    }

    @Test
    void shouldIncrementRepetitionToLearned() {
        var word = restoredWordInfo(10, 9, 0);
        word.incrementRepetition();
        assertThat(word.getCurrentRepetitions()).isEqualTo(10);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
    }

    @Test
    void shouldStayLearnedWhenIncrementingBeyondTarget() {
        var word = restoredWordInfo(10, 10, 0);
        word.incrementRepetition();
        assertThat(word.getCurrentRepetitions()).isEqualTo(11);
        assertThat(word.getStatus()).isEqualTo(WordStatus.LEARNED);
    }

    @Test
    void shouldResetLearnedWord() {
        var word = restoredWordInfo(10, 10, 1);
        word.resetLearning();
        assertThat(word.getCurrentRepetitions()).isZero();
        assertThat(word.getResetCount()).isEqualTo(2);
        assertThat(word.getStatus()).isEqualTo(WordStatus.NEW);
    }

    @Test
    void shouldRejectResetForNewWordWithoutMutation() {
        var word = restoredWordInfo(10, 0, 0);
        assertThatThrownBy(word::resetLearning)
                .isInstanceOf(WordResetNotAllowedException.class);
        assertThat(word.getCurrentRepetitions()).isZero();
        assertThat(word.getResetCount()).isZero();
    }

    @Test
    void shouldRejectResetForInProgressWordWithoutMutation() {
        var word = restoredWordInfo(10, 5, 0);
        assertThatThrownBy(word::resetLearning)
                .isInstanceOf(WordResetNotAllowedException.class);
        assertThat(word.getCurrentRepetitions()).isEqualTo(5);
        assertThat(word.getResetCount()).isZero();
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
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldNotReflectMutationOfSourceTranslationsAfterFactoryCreation() {
        var translations = new HashSet<>(Set.of("яблоко"));
        var word = factory.create(new Word("apple"), translations, PartOfSpeech.NOUN);
        translations.add("груша");
        assertThat(word.getTranslations()).containsExactly("яблоко");
    }

    @Test
    void shouldNotReflectMutationOfSourceTranslationsAfterRestore() {
        var translations = new HashSet<>(Set.of("яблоко"));
        var word = WordInfo.restore(generate(), new Word("apple"), translations, PartOfSpeech.NOUN,
                10, 0, 0);
        translations.add("груша");
        assertThat(word.getTranslations()).containsExactly("яблоко");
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
    void shouldPreserveValidStateAfterIncrementRepetition() {
        var word = restoredWordInfo(10, 9, 0);
        word.incrementRepetition();
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }

    @Test
    void shouldPreserveValidStateAfterResetLearning() {
        var word = restoredWordInfo(10, 10, 1);
        word.resetLearning();
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }

    @Test
    void shouldPreserveValidStateAfterRejectedResetLearning() {
        var word = restoredWordInfo(10, 0, 0);
        assertThatThrownBy(word::resetLearning)
                .isInstanceOf(WordResetNotAllowedException.class);
        assertThat(specs.validForCreation().isSatisfiedBy(word)).isTrue();
    }
}
