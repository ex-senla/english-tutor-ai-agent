package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;
import org.junit.jupiter.api.Test;

/** T-P3-04: у каждого значения {@link ExerciseType} ровно один контракт, иначе — ошибка старта. */
class ExerciseTypeContractsTest {

    @Test
    void shouldResolveEveryTypeToItsOwnContract() {
        var registry = new ExerciseTypeContracts(List.of(new GapFillContract(), new MultipleChoiceContract()));

        for (var type : ExerciseType.values()) {
            assertThat(registry.forType(type).type()).isEqualTo(type);
        }
        assertThat(registry.all()).hasSize(ExerciseType.values().length);
    }

    @Test
    void shouldFailWhenATypeHasNoContract() {
        assertThatThrownBy(() -> new ExerciseTypeContracts(List.of(new GapFillContract())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MULTIPLE_CHOICE");
    }

    @Test
    void shouldFailWhenATypeHasTwoContracts() {
        assertThatThrownBy(() -> new ExerciseTypeContracts(
                List.of(new GapFillContract(), new GapFillContract(), new MultipleChoiceContract())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FILL_IN_THE_BLANK");
    }

    @Test
    void shouldFailWhenNoContractsAreRegistered() {
        assertThatThrownBy(() -> new ExerciseTypeContracts(List.of()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void contractsShouldDifferInRulesNotJustInTheOptionsField() {
        var gapFill = new GapFillContract();
        var multipleChoice = new MultipleChoiceContract();
        var gapFillItems = List.of(new CandidateItem("She ___ (go) to work.", List.of(), "goes"));
        var multipleChoiceItems = List.of(
                new CandidateItem("She ___ to work.", List.of("go", "goes", "going", "gone"), "goes"));

        // AC-T2: каждый контракт принимает свой образец и отвергает образец другого типа
        assertThat(gapFill.checkStructure(gapFillItems)).isEmpty();
        assertThat(multipleChoice.checkStructure(multipleChoiceItems)).isEmpty();
        assertThat(multipleChoice.checkStructure(gapFillItems)).isNotEmpty();
        assertThat(gapFill.checkStructure(multipleChoiceItems)).isNotEmpty();
        assertThat(gapFill.promptResource()).isNotEqualTo(multipleChoice.promptResource());
    }
}
