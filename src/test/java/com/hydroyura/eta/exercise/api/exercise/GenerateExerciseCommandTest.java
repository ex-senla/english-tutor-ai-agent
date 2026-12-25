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
    void shouldKeepItemCountOptionalByDefault() {
        var legacy = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "B1", Set.of());
        var withRemark = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"), null, DictionaryId.generate(),
                "B1", Set.of(), "remark");

        assertThat(legacy.itemCount()).isNull();
        assertThat(withRemark.itemCount()).isNull();
    }

    @Test
    void shouldAcceptPositiveItemCount() {
        var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                ReviewTopic.INSTANCE, null, DictionaryId.generate(), "B1", Set.of(), null, 2);

        assertThat(command.itemCount()).isEqualTo(2);
    }

    @Test
    void shouldRejectItemCountBelowOne() {
        assertThatThrownBy(() -> new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, ReviewTopic.INSTANCE, null, DictionaryId.generate(), "B1",
                Set.of(), null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("itemCount");
        assertThatThrownBy(() -> new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, ReviewTopic.INSTANCE, null, DictionaryId.generate(), "B1",
                Set.of(), null, -1))
                .isInstanceOf(IllegalArgumentException.class);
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
