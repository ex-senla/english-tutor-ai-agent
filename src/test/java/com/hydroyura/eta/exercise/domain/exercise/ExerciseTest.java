package com.hydroyura.eta.exercise.domain.exercise;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseTest {

    @Test
    void shouldCreateExercise() {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("animals"), null, Set.of(WordInfoId.generate()));
        assertThat(exercise.getId()).isNotNull();
        assertThat(exercise.getType()).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(exercise.getTopic()).isEqualTo(new CatalogTopic("animals"));
        assertThat(exercise.getThematicTopic()).isNull();
        assertThat(exercise.getWordInfoIds()).hasSize(1);
        assertThat(exercise.getStatus()).isEqualTo(ExerciseStatus.GENERATED);
    }

    @Test
    void shouldStoreThematicTopic() {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Animals"), "Travel", Set.of(WordInfoId.generate()));
        assertThat(exercise.getTopic()).isEqualTo(new CustomTopic("Animals"));
        assertThat(exercise.getThematicTopic()).isEqualTo("Travel");
    }
}
