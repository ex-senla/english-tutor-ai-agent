package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class MultipleChoiceContractTest {

    private final MultipleChoiceContract contract = new MultipleChoiceContract();

    private static CandidateItem item(List<String> options, String answer) {
        return new CandidateItem("I ___ home yesterday.", options, answer);
    }

    @Test
    void shouldDeclareItsTypeAndPromptResource() {
        assertThat(contract.type()).isEqualTo(ExerciseType.MULTIPLE_CHOICE);
        assertThat(contract.promptResource()).isEqualTo("/exercise/prompts/types/multiple-choice.txt");
    }

    @Test
    void shouldAcceptValidSample() {
        var items = List.of(item(List.of("go", "went", "gone", "going"), "went"));

        assertThat(contract.validateItem(items.getFirst(), 0)).isEmpty();
        assertThat(contract.validateSet(items)).isEmpty();
    }

    @Test
    void shouldRejectMissingOptions() {
        assertThat(contract.validateItem(item(List.of(), "went"), 0)).extracting(Violation::code)
                .containsExactly(ViolationCode.MISSING_FIELD);
    }

    @Test
    void shouldRejectThreeOptions() {
        assertThat(contract.validateItem(item(List.of("go", "went", "gone"), "went"), 0))
                .extracting(Violation::code).containsExactly(ViolationCode.TYPE_MISMATCH);
    }

    @Test
    void shouldRejectFiveOptions() {
        assertThat(contract.validateItem(item(List.of("go", "went", "gone", "going", "goes"), "went"), 0))
                .extracting(Violation::code).containsExactly(ViolationCode.TYPE_MISMATCH);
    }

    @Test
    void shouldRejectBlankOption() {
        assertThat(contract.validateItem(item(List.of("go", "went", " ", "going"), "went"), 0))
                .extracting(Violation::code).containsExactly(ViolationCode.MISSING_FIELD);
    }

    @Test
    void shouldRejectHintInMultipleChoice() {
        var hinted = new CandidateItem("She ___ (go) to work.", List.of("go", "goes", "going", "gone"), "goes");

        assertThat(contract.validateItem(hinted, 0)).extracting(Violation::code)
                .contains(ViolationCode.HINT_FORBIDDEN);
    }

    @Test
    void shouldRejectAnswerThatIsNotOneOfTheOptions() {
        assertThat(contract.validateItem(item(List.of("go", "went", "gone", "going"), "came"), 0))
                .extracting(Violation::code).containsExactly(ViolationCode.ANSWER_NOT_IN_OPTIONS);
    }

    @Test
    void shouldRequireExactTextOfTheOptionIncludingCase() {
        assertThat(contract.validateItem(item(List.of("go", "went", "gone", "going"), "Went"), 0))
                .extracting(Violation::code).containsExactly(ViolationCode.ANSWER_NOT_IN_OPTIONS);
    }

    @Test
    void shouldRejectEquivalentOptionsByContraction() {
        var items = List.of(item(List.of("doesn't", "does not", "don't", "do not"), "doesn't"));

        assertThat(contract.validateSet(items)).extracting(Violation::code)
                .contains(ViolationCode.AMBIGUOUS_OPTIONS);
    }

    @Test
    void shouldRejectDuplicateOptionsAfterNormalization() {
        var items = List.of(item(List.of("go", "GO", "gone", "going"), "go"));

        assertThat(contract.validateSet(items)).extracting(Violation::code)
                .contains(ViolationCode.AMBIGUOUS_OPTIONS);
    }

    @Test
    void shouldRenderContentLikeBeforeWithLetteredOptions() {
        var items = List.of(item(List.of("go", "went", "gone", "going"), "went"),
                new CandidateItem("She ___ to work.", List.of("go", "goes", "going", "gone"), "goes"));

        assertThat(contract.renderContent(items)).isEqualTo("""
                1. I ___ home yesterday.
                A) go
                B) went
                C) gone
                D) going
                2. She ___ to work.
                A) go
                B) goes
                C) going
                D) gone""");
    }

    @Test
    void normalizeShouldKeepAnswerTextAndBalancePositions() {
        var items = List.of(
                item(List.of("go", "goes", "going", "gone"), "goes"),
                item(List.of("play", "plays", "playing", "played"), "plays"),
                item(List.of("study", "studies", "studying", "studied"), "studies"),
                item(List.of("have", "has", "having", "haves"), "has"));

        var normalized = new MultipleChoiceContract(42L).normalize(items);

        assertThat(normalized).hasSize(4);
        for (var i = 0; i < normalized.size(); i++) {
            var result = normalized.get(i);
            assertThat(result.options()).containsExactlyInAnyOrderElementsOf(items.get(i).options());
            assertThat(result.answer()).isEqualTo(items.get(i).answer());
            assertThat(result.options()).contains(result.answer());
        }
        // ровно 4 пункта: каждая позиция занята ровно одним правильным вариантом
        var positions = normalized.stream().map(result -> result.options().indexOf(result.answer())).toList();
        assertThat(positions).containsExactlyInAnyOrder(0, 1, 2, 3);
    }
}
