package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.SeededMocksIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GenerateExerciseAtomicityTest extends SeededMocksIntegrationTestBase {

    @Autowired
    private GenerateExercise generateExercise;

    @Autowired
    private RegisterTeacher registerTeacher;

    @Test
    void shouldPersistExerciseWithoutIncrementingWords() {
        when(findWords.findByDictionaryIdAndWordIds(any(), any())).thenReturn(Set.of());
        when(exerciseGenerator.generate(any(), any(), any())).thenReturn(new ExerciseDraft(
                "content", List.of("answer"), List.of()));

        var teacherId = registerTeacher.execute(new RegisterTeacherCommand(41_001L, "Teacher"));
        var command = new GenerateExerciseCommand(teacherId, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, DictionaryId.generate(), "A2", Set.of());

        generateExercise.execute(command);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise", Integer.class)).isEqualTo(1);
        verify(incrementWordRepetitions, never()).execute(any(), any());
    }
}
