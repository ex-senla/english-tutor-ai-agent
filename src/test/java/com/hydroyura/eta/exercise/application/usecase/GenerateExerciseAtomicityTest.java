package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.SeededMocksIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

class GenerateExerciseAtomicityTest extends SeededMocksIntegrationTestBase {

    @Autowired
    private GenerateExercise generateExercise;

    @Test
    void shouldNotPersistExerciseWhenIncrementFails() {
        when(findWords.findByDictionaryIdAndWordIds(any(), any())).thenReturn(Set.of());
        when(exerciseGenerator.generate(any(), any(), any())).thenReturn(new ExerciseDraft(
                "content", List.of("answer"), List.of()));
        doThrow(new RuntimeException("boom")).when(incrementWordRepetitions).execute(any(), any());

        var command = new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "A2", Set.of());

        assertThatThrownBy(() -> generateExercise.execute(command)).isInstanceOf(RuntimeException.class);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise", Integer.class)).isZero();
    }
}
