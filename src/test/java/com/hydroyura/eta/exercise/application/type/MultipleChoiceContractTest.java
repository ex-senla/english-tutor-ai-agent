package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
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

        assertThat(contract.checkStructure(items)).isEmpty();
    }

    @Test
    void shouldRejectMissingOptions() {
        assertThat(contract.checkStructure(List.of(item(List.of(), "went"))))
                .containsExactly("item 1: expected exactly 4 options but found 0");
    }

    @Test
    void shouldRejectThreeOptions() {
        assertThat(contract.checkStructure(List.of(item(List.of("go", "went", "gone"), "went"))))
                .containsExactly("item 1: expected exactly 4 options but found 3");
    }

    @Test
    void shouldRejectFiveOptions() {
        assertThat(contract.checkStructure(List.of(item(List.of("go", "went", "gone", "going", "goes"), "went"))))
                .containsExactly("item 1: expected exactly 4 options but found 5");
    }

    @Test
    void shouldRejectBlankOption() {
        assertThat(contract.checkStructure(List.of(item(List.of("go", "went", " ", "going"), "went"))))
                .containsExactly("item 1: options must not be blank");
    }

    @Test
    void shouldRejectAnswerThatIsNotOneOfTheOptions() {
        assertThat(contract.checkStructure(List.of(item(List.of("go", "went", "gone", "going"), "came"))))
                .containsExactly("item 1: answer must be exactly one of the options");
    }

    @Test
    void shouldRequireExactTextOfTheOptionIncludingCase() {
        assertThat(contract.checkStructure(List.of(item(List.of("go", "went", "gone", "going"), "Went"))))
                .containsExactly("item 1: answer must be exactly one of the options");
    }

    @Test
    void shouldRejectBlankSentenceAndBlankAnswer() {
        var items = List.of(new CandidateItem("", List.of("a", "b", "c", "d"), ""));

        assertThat(contract.checkStructure(items))
                .containsExactly("item 1: sentence is blank", "item 1: answer is blank");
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
}
