package com.hydroyura.eta.exercise.api.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Issue #103, A-01…A-07: представление пяти типов (метки, инструкции, формат ответа, {@code usesLlm}). */
class ExerciseTypePresentationTest {

    private static final Pattern CYRILLIC = Pattern.compile("\\p{IsCyrillic}");

    @Test
    void shouldContainExactlyFiveValuesWithStableNames() {
        assertThat(ExerciseType.values()).extracting(Enum::name)
                .containsExactly("FILL_IN_THE_BLANK", "MULTIPLE_CHOICE", "MATCHING",
                        "SENTENCE_TRANSFORMATION", "OPEN_CLOZE");
    }

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void everyNameShouldFitPersistedColumn(ExerciseType type) {
        assertThat(type.name().length()).isLessThanOrEqualTo(32);
    }

    @Test
    void newTypesShouldDeclareApprovedLabels() {
        assertThat(ExerciseType.MATCHING.label()).isEqualTo("Matching");
        assertThat(ExerciseType.SENTENCE_TRANSFORMATION.label()).isEqualTo("Sentence transformation");
        assertThat(ExerciseType.OPEN_CLOZE.label()).isEqualTo("Open cloze");
    }

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void studentDirectionsShouldBeNonBlankEnglish(ExerciseType type) {
        assertThat(type.studentDirections()).isNotBlank();
        assertThat(CYRILLIC.matcher(type.studentDirections()).find()).isFalse();
    }

    @Test
    void newTypesShouldDeclareAnswerFormats() {
        assertThat(ExerciseType.MATCHING.answerFormat()).isEqualTo(AnswerFormat.SELECT_OPTION);
        assertThat(ExerciseType.SENTENCE_TRANSFORMATION.answerFormat()).isEqualTo(AnswerFormat.WRITE_IN);
        assertThat(ExerciseType.OPEN_CLOZE.answerFormat()).isEqualTo(AnswerFormat.WRITE_IN);
    }

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void usesLlmShouldBeFalseOnlyForMatching(ExerciseType type) {
        assertThat(type.usesLlm()).isEqualTo(type != ExerciseType.MATCHING);
    }

    @Test
    void existingTypesShouldNotBeRenamedOrChanged() {
        assertThat(ExerciseType.FILL_IN_THE_BLANK.label()).isEqualTo("Fill in the blank");
        assertThat(ExerciseType.FILL_IN_THE_BLANK.studentDirections())
                .isEqualTo("Complete each sentence with the missing word or phrase.");
        assertThat(ExerciseType.FILL_IN_THE_BLANK.answerFormat()).isEqualTo(AnswerFormat.WRITE_IN);
        assertThat(ExerciseType.MULTIPLE_CHOICE.label()).isEqualTo("Multiple choice");
        assertThat(ExerciseType.MULTIPLE_CHOICE.studentDirections())
                .isEqualTo("Read each sentence and select the correct option.");
        assertThat(ExerciseType.MULTIPLE_CHOICE.answerFormat()).isEqualTo(AnswerFormat.SELECT_OPTION);
    }
}
