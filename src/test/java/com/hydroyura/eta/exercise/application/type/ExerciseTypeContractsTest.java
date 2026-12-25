package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;
import org.junit.jupiter.api.Test;

/** T-P3-04 / A-08…A-10: у каждого значения {@link ExerciseType} ровно один контракт, иначе — ошибка старта. */
class ExerciseTypeContractsTest {

    @Test
    void shouldResolveEveryTypeToItsOwnContract() {
        var registry = ExerciseLlmFixtures.allContracts();

        for (var type : ExerciseType.values()) {
            assertThat(registry.forType(type).type()).isEqualTo(type);
        }
        assertThat(registry.all()).hasSize(ExerciseType.values().length);
        assertThat(registry.all()).hasSize(5);
    }

    @Test
    void shouldFailWhenATypeHasNoContract() {
        assertThatThrownBy(() -> new ExerciseTypeContracts(List.of(new GapFillContract())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MULTIPLE_CHOICE");
    }

    @Test
    void shouldFailWhenNewTypeContractIsMissing() {
        var withoutMatching = List.<ExerciseTypeContract>of(new GapFillContract(), new MultipleChoiceContract(),
                new OpenClozeContract(), new SentenceTransformationContract());

        assertThatThrownBy(() -> new ExerciseTypeContracts(withoutMatching))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MATCHING");
    }

    @Test
    void shouldFailWhenATypeHasTwoContracts() {
        var duplicated = List.<ExerciseTypeContract>of(new GapFillContract(), new GapFillContract(),
                new MultipleChoiceContract(), new MatchingContract(), new SentenceTransformationContract(),
                new OpenClozeContract());

        assertThatThrownBy(() -> new ExerciseTypeContracts(duplicated))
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
        var gapFillItem = new CandidateItem("She ___ (go) to work.", List.of(), "goes");
        var multipleChoiceItem = new CandidateItem("She ___ to work.", List.of("go", "goes", "going", "gone"),
                "goes");

        // AC-T2: каждый контракт принимает свой образец и отвергает образец другого типа
        assertThat(gapFill.validateItem(gapFillItem, 0)).isEmpty();
        assertThat(multipleChoice.validateItem(multipleChoiceItem, 0)).isEmpty();
        assertThat(multipleChoice.validateItem(gapFillItem, 0)).isNotEmpty();
        assertThat(gapFill.validateItem(multipleChoiceItem, 0)).isNotEmpty();
        assertThat(gapFill.promptResource()).isNotEqualTo(multipleChoice.promptResource());
    }
}
