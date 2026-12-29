package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GapFillContractTest {

    private final GapFillContract contract = new GapFillContract();

    private static CandidateItem item(String sentence, String answer) {
        return new CandidateItem(sentence, List.of(), answer);
    }

    @Test
    void shouldDeclareItsTypeAndPromptResource() {
        assertThat(contract.type()).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(contract.promptResource()).contains("/exercise/prompts/types/gap-fill.txt");
    }

    @Test
    void shouldAcceptValidItemWithHint() {
        assertThat(contract.validateItem(item("She ___ (go) to work.", "goes"), 0)).isEmpty();
        assertThat(contract.validateSet(List.of(item("She ___ (go) to work.", "goes")))).isEmpty();
    }

    @Test
    void shouldAcceptFunctionWordAnswerWithoutHint() {
        assertThat(contract.validateItem(item("___ your brother like pizza?", "Does"), 0)).isEmpty();
        assertThat(contract.validateItem(item("___ (\u00A0\u202F) your brother like pizza?", "Does"), 0)).isEmpty();
    }

    @Test
    void shouldRejectOptionsInGapFill() {
        var withOptions = new CandidateItem("She ___ to work.", List.of("goes"), "goes");

        assertThat(contract.validateItem(withOptions, 0)).extracting(Violation::code)
                .contains(ViolationCode.TYPE_MISMATCH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"She ___ to work every day.",
            "She ___ () to work every day.",
            "She ___ (   ) to work every day.",
            "She ___ (\u00A0) to work every day.",
            "She ___ (\u202F) to work every day.",
            "She (go) ___ to work every day."})
    void shouldRejectContentAnswerWithoutHintAfterTheBlank(String sentence) {
        var codes = assertThat(contract.validateItem(item(sentence, "goes"), 0)).extracting(Violation::code);
        if (sentence.startsWith("She (go)")) {
            codes.containsExactly(ViolationCode.HINT_FORBIDDEN, ViolationCode.HINT_MISSING);
        } else {
            codes.containsExactly(ViolationCode.HINT_MISSING);
        }
    }

    @Test
    void shouldRejectParenthesesOtherThanTheHint() {
        assertThat(contract.validateItem(item("She (really) ___ (go) to work.", "goes"), 0))
                .extracting(Violation::code).contains(ViolationCode.HINT_FORBIDDEN);
    }

    @Test
    void shouldRejectAnswerLongerThanFourWords() {
        assertThat(contract.validateItem(item("She ___ (go) to work.", "is going to work now"), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldRejectAnswerWithSlash() {
        assertThat(contract.validateItem(item("She ___ to work.", "go/goes"), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldRejectAnswerWithOr() {
        assertThat(contract.validateItem(item("She ___ to work.", "go or goes"), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldRejectAnswerWithParentheses() {
        assertThat(contract.validateItem(item("She ___ to work.", "goes (now)"), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldRejectAnswerContainingBlank() {
        assertThat(contract.validateItem(item("She ___ to work.", "goes ___"), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldPointAtTheOffendingItem() {
        var violation = contract.validateItem(item("She ___ to work.", "goes"), 1).getFirst();

        assertThat(violation.itemIndex()).isEqualTo(1);
        assertThat(violation.message()).startsWith("item 2: ");
    }

    @Test
    void shouldRenderContentLikeBefore() {
        var items = List.of(item("Last summer, I ___ (travel) to the mountains.", "travelled"),
                item("___ your brother like pizza?", "Does"));

        assertThat(contract.renderContent(items)).isEqualTo(
                "1. Last summer, I ___ (travel) to the mountains.\n2. ___ your brother like pizza?");
    }

    @Test
    void normalizeShouldBeIdentity() {
        var items = List.of(item("She ___ (go) to work.", "goes"));

        assertThat(contract.normalize(items)).isEqualTo(items);
    }
}
