package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class SentenceTransformationContractTest {

    private final SentenceTransformationContract contract = new SentenceTransformationContract();

    private static CandidateItem item(String sentence, String answer) {
        return new CandidateItem(sentence, List.of(), answer);
    }

    @Test
    void shouldDeclareItsTypeAndPromptResource() {
        assertThat(contract.type()).isEqualTo(ExerciseType.SENTENCE_TRANSFORMATION);
        assertThat(contract.promptResource()).contains("/exercise/prompts/types/sentence-transformation.txt");
        assertThat(contract.usesLlm()).isTrue();
        assertThat(contract.validatesSentenceShape()).isTrue();
        assertThat(contract.validatesCefrLength()).isTrue();
    }

    @Test
    void shouldAcceptValidItem() {
        assertThat(contract.validateItem(item("Rewrite in the past simple: I go to school every day.",
                "I went to school every day."), 0)).isEmpty();
    }

    @Test
    void shouldRejectBlankInSentence() {
        assertThat(contract.validateItem(item("Rewrite in the past simple: I ___ to school every day.",
                "I went to school every day."), 0))
                .extracting(Violation::code).contains(ViolationCode.TYPE_MISMATCH);
    }

    @Test
    void shouldRejectOptions() {
        var withOptions = new CandidateItem("Rewrite in the past simple: I go to school every day.",
                List.of("I went to school every day."), "I went to school every day.");

        assertThat(contract.validateItem(withOptions, 0)).extracting(Violation::code)
                .contains(ViolationCode.TYPE_MISMATCH);
    }

    @Test
    void shouldRejectOneWordAnswer() {
        assertThat(contract.validateItem(item("Rewrite as a full sentence: She left.", "Left."), 0))
                .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
    }

    @Test
    void shouldAcceptTwoWordAnswer() {
        assertThat(contract.validateItem(item("Rewrite as a full sentence: She left.", "She left."), 0)).isEmpty();
    }

    @Test
    void shouldRejectAnswerWithAlternativesOrMarkers() {
        for (var answer : List.of("She went/walks", "She went or left", "She (went) home", "She ___ home.")) {
            assertThat(contract.validateItem(item("Rewrite: She goes home.", answer), 0))
                    .as(answer)
                    .extracting(Violation::code).contains(ViolationCode.ANSWER_INVALID);
        }
    }

    @Test
    void shouldAcceptAnswerWithoutTrailingPunctuation() {
        assertThat(contract.validateItem(item("Rewrite: I go to school.", "I went to school"), 0)).isEmpty();
    }

    @Test
    void levelBasisSentenceShouldUseTextAfterFirstColon() {
        assertThat(contract.levelBasisSentence("Rewrite in the past simple: I go to school."))
                .isEqualTo("I go to school.");
    }

    @Test
    void levelBasisSentenceShouldReturnWholeSentenceWithoutColon() {
        assertThat(contract.levelBasisSentence("I go to school every day."))
                .isEqualTo("I go to school every day.");
    }

    @Test
    void levelBasisSentenceShouldUseTextAfterFirstOfTwoColons() {
        assertThat(contract.levelBasisSentence("Task: note: I go to school."))
                .isEqualTo("note: I go to school.");
    }

    @Test
    void shouldParseMarkdownFenceAndRejectGarbage() {
        var fenced = contract.parse(
                "```json\n{\"items\":[{\"sentence\":\"Rewrite: I go.\",\"answer\":\"I went.\"}]}\n```");

        assertThat(fenced).containsExactly(new CandidateItem("Rewrite: I go.", List.of(), "I went."));
        assertThatThrownBy(() -> contract.parse("not json")).isInstanceOf(LlmResponseFormatException.class);
    }

    @Test
    void shouldRenderContentWithoutOptions() {
        var items = List.of(item("Rewrite: I go to school.", "I went to school."),
                item("Rewrite: She likes tea.", "She does not like tea."));

        assertThat(contract.renderContent(items))
                .isEqualTo("1. Rewrite: I go to school.\n2. Rewrite: She likes tea.");
    }

    @Test
    void validateSetShouldBeEmpty() {
        assertThat(contract.validateSet(List.of(item("Rewrite: I go.", "I went.")))).isEmpty();
    }
}
