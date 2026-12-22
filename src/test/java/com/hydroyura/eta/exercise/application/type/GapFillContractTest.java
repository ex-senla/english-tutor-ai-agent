package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;
import org.junit.jupiter.api.Test;

class GapFillContractTest {

    private final GapFillContract contract = new GapFillContract();

    @Test
    void shouldDeclareItsTypeAndPromptResource() {
        assertThat(contract.type()).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(contract.promptResource()).isEqualTo("/exercise/prompts/types/gap-fill.txt");
    }

    @Test
    void shouldAcceptValidSample() {
        var items = List.of(new CandidateItem("Last summer, I ___ (travel) to the mountains.", List.of(), "travelled"),
                new CandidateItem("___ your brother like pizza?", List.of(), "Does"));

        assertThat(contract.checkStructure(items)).isEmpty();
    }

    @Test
    void shouldRejectEmptyItems() {
        assertThat(contract.checkStructure(List.of())).containsExactly("the response contains no items");
    }

    @Test
    void shouldRejectBlankSentenceAndBlankAnswer() {
        var items = List.of(new CandidateItem("   ", List.of(), ""));

        assertThat(contract.checkStructure(items)).containsExactly(
                "item 1: sentence is blank", "item 1: answer is blank");
    }

    @Test
    void shouldRejectBlankAnswerOnly() {
        var items = List.of(new CandidateItem("I ___ home yesterday.", List.of(), "   "));

        assertThat(contract.checkStructure(items)).containsExactly("item 1: answer is blank");
    }

    @Test
    void shouldRejectOptionsInGapFill() {
        var items = List.of(new CandidateItem("I ___ home yesterday.", List.of("went"), "went"));

        assertThat(contract.checkStructure(items))
                .containsExactly("item 1: gap fill items must not have options");
    }

    @Test
    void shouldPointAtTheOffendingItem() {
        var items = List.of(new CandidateItem("I ___ home.", List.of(), "went"),
                new CandidateItem("She ___ home.", List.of(), ""));

        assertThat(contract.checkStructure(items)).containsExactly("item 2: answer is blank");
    }

    @Test
    void shouldRenderContentLikeBefore() {
        var items = List.of(new CandidateItem("Last summer, I ___ (travel) to the mountains.", List.of(), "travelled"),
                new CandidateItem("___ your brother like pizza?", List.of(), "Does"));

        assertThat(contract.renderContent(items)).isEqualTo(
                "1. Last summer, I ___ (travel) to the mountains.\n2. ___ your brother like pizza?");
    }
}
