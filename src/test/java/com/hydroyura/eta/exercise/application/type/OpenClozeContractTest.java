package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class OpenClozeContractTest {

    private final OpenClozeContract contract = new OpenClozeContract();

    private static CandidateItem item(String sentence, String answer) {
        return new CandidateItem(sentence, List.of(), answer);
    }

    private static CandidateItem withOptions(String sentence, List<String> options, String answer) {
        return new CandidateItem(sentence, options, answer);
    }

    @Test
    void shouldDeclareItsTypeAndPromptResource() {
        assertThat(contract.type()).isEqualTo(ExerciseType.OPEN_CLOZE);
        assertThat(contract.promptResource()).contains("/exercise/prompts/types/open-cloze.txt");
        assertThat(contract.usesLlm()).isTrue();
        assertThat(contract.validatesSentenceShape()).isTrue();
        assertThat(contract.validatesCefrLength()).isTrue();
    }

    @Test
    void shouldAcceptValidItem() {
        assertThat(contract.validateItem(item("She ___ to school every weekday morning.", "walks"), 0)).isEmpty();
    }

    @Test
    void shouldRejectMissingBlank() {
        assertThat(contract.validateItem(item("She walks to school.", "walks"), 0))
                .extracting(Violation::code).containsExactly(ViolationCode.BLANK_COUNT);
    }

    @Test
    void shouldRejectTwoBlanks() {
        assertThat(contract.validateItem(item("She ___ to ___ school.", "walks"), 0))
                .extracting(Violation::code).contains(ViolationCode.BLANK_COUNT);
    }

    @Test
    void shouldRejectParenthesesHint() {
        assertThat(contract.validateItem(item("She ___ (walk) to school.", "walks"), 0))
                .extracting(Violation::code).contains(ViolationCode.HINT_FORBIDDEN);
    }

    @Test
    void shouldRejectAnyParenthesisEvenEmptyPair() {
        for (var sentence : List.of("She ___ to (school) every day.", "She ( ___ to school every day.",
                "She ___ to school every day.)", "She ___ () to school every day.")) {
            assertThat(contract.validateItem(item(sentence, "walks"), 0))
                    .as(sentence)
                    .extracting(Violation::code).contains(ViolationCode.HINT_FORBIDDEN);
        }
    }

    @Test
    void shouldRejectOptions() {
        assertThat(contract.validateItem(withOptions("She ___ to school every morning.", List.of("walks"), "walks"),
                0)).extracting(Violation::code).contains(ViolationCode.TYPE_MISMATCH);
    }

    @Test
    void shouldAcceptEmptyOptionsList() {
        assertThat(contract.validateItem(withOptions("She ___ to school every morning.", List.of(), "walks"), 0))
                .isEmpty();
    }

    @Test
    void shouldAcceptAnswersUpToThreeWords() {
        assertThat(contract.validateItem(item("She ___ to school every morning.", "walks"), 0)).isEmpty();
        assertThat(contract.validateItem(item("She ___ to school every morning.", "is walking"), 0)).isEmpty();
        assertThat(contract.validateItem(item("She ___ to school every morning.", "will be walking"), 0)).isEmpty();
    }

    @Test
    void shouldRejectAnswerLongerThanThreeWords() {
        assertThat(contract.validateItem(item("She ___ to school every morning.", "will be walking now"), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldRejectAnswerWithAlternativesOrMarkers() {
        for (var answer : List.of("walk/walks", "walk or walks", "walk (now)", "walk ___")) {
            assertThat(contract.validateItem(item("She ___ to school every morning.", answer), 0))
                    .as(answer)
                    .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
        }
    }

    @Test
    void shouldLeaveBlankAnswerToCommonValidator() {
        assertThat(contract.validateItem(item("She ___ to school every morning.", "   "), 0)).isEmpty();
    }

    @Test
    void shouldParseMarkdownFenceAndRejectGarbage() {
        var fenced = contract.parse(
                "```json\n{\"items\":[{\"sentence\":\"She ___ to school.\",\"answer\":\"walks\"}]}\n```");

        assertThat(fenced).containsExactly(new CandidateItem("She ___ to school.", List.of(), "walks"));
        assertThatThrownBy(() -> contract.parse("not json")).isInstanceOf(LlmResponseFormatException.class);
    }

    @Test
    void shouldRenderContentWithoutOptions() {
        var items = List.of(item("She ___ to school every morning.", "walks"),
                item("They ___ football on Sundays.", "play"));

        assertThat(contract.renderContent(items))
                .isEqualTo("1. She ___ to school every morning.\n2. They ___ football on Sundays.");
    }

    @Test
    void validateSetShouldBeEmpty() {
        assertThat(contract.validateSet(List.of(item("She ___ to school every morning.", "walks")))).isEmpty();
    }

    @Test
    void shouldPointAtOffendingItem() {
        var violation = contract.validateItem(item("She walks to school every morning.", "walks"), 1).getFirst();

        assertThat(violation.itemIndex()).isEqualTo(1);
        assertThat(violation.message()).startsWith("item 2: ");
    }
}
