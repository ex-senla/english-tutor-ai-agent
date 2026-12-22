package com.hydroyura.eta.exercise.api.exercise;

import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenerateExerciseCommandTest {

    @Test
    void shouldAcceptCatalogTopic() {
        new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "B1", Set.of());
    }

    @Test
    void shouldAcceptCustomTopic() {
        new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Past Simple"), null, DictionaryId.generate(), "B1", Set.of());
    }

    @Test
    void shouldAcceptNullThematicTopic() {
        new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "B1", Set.of());
    }

    @Test
    void shouldAcceptBlankThematicTopic() {
        new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), "   ", DictionaryId.generate(), "B1", Set.of());
    }

    @Test
    void shouldRejectNullTeacherId() {
        assertThatThrownBy(() -> new GenerateExerciseCommand(null, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "B1", Set.of()))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("teacherId");
    }

    @Test
    void shouldCarryTeacherIdAndKeepRemarkOptional() {
        var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "B1", Set.of());

        assertThat(command.teacherId()).isEqualTo(ExerciseAccessFixtures.TEACHER_ID);
        assertThat(command.remark()).isNull();
    }

    @Test
    void shouldRejectNullTopic() {
        assertThatThrownBy(() -> new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                null, null, DictionaryId.generate(), "B1", Set.of()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectBlankCatalogTopic() {
        assertThatThrownBy(() -> new CatalogTopic("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectBlankCustomTopic() {
        assertThatThrownBy(() -> new CustomTopic("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectNullCefrLevel() {
        assertThatThrownBy(() -> new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), null, Set.of()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectBlankCefrLevel() {
        assertThatThrownBy(() -> new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "  ", Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cefrLevel");
    }
}
