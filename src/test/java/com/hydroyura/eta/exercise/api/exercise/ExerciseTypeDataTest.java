package com.hydroyura.eta.exercise.api.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** T-P3-13: данные типа заданы у каждого значения; имена значений (и колонка хранения) не изменились. */
class ExerciseTypeDataTest {

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void everyTypeShouldDeclareLabelDirectionsAndAnswerFormat(ExerciseType type) {
        assertThat(type.label()).isNotBlank();
        assertThat(type.studentDirections()).isNotBlank();
        assertThat(type.answerFormat()).isNotNull();
    }

    @Test
    void gapFillShouldBeWrittenIn() {
        var type = ExerciseType.FILL_IN_THE_BLANK;

        assertThat(type.label()).isEqualTo("Fill in the blank");
        assertThat(type.studentDirections()).isEqualTo("Complete each sentence with the missing word or phrase.");
        assertThat(type.answerFormat()).isEqualTo(AnswerFormat.WRITE_IN);
    }

    @Test
    void multipleChoiceShouldSelectAnOption() {
        var type = ExerciseType.MULTIPLE_CHOICE;

        assertThat(type.label()).isEqualTo("Multiple choice");
        assertThat(type.studentDirections()).isEqualTo("Read each sentence and select the correct option.");
        assertThat(type.answerFormat()).isEqualTo(AnswerFormat.SELECT_OPTION);
    }

    @Test
    void enumValueNamesShouldStayStableBecauseTheyArePersisted() {
        assertThat(ExerciseType.values()).extracting(Enum::name)
                .containsExactly("FILL_IN_THE_BLANK", "MULTIPLE_CHOICE", "MATCHING",
                        "SENTENCE_TRANSFORMATION", "OPEN_CLOZE");
    }
}
