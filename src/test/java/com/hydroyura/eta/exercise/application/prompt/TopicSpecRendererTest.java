package com.hydroyura.eta.exercise.application.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

class TopicSpecRendererTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    @Test
    void shouldRenderEverySpecificationSectionInOrder() {
        var spec = CATALOG.topicSpec("present-simple").orElseThrow();

        var text = TopicSpecRenderer.render(spec);

        var sections = List.of("Learning objectives:", "Grammar rules:", "Correct examples:",
                "Common learner errors (never use the incorrect forms as correct answers):", "Allowed:",
                "Do not use:");
        assertThat(text).startsWith(spec.description());
        var previous = -1;
        for (var section : sections) {
            var index = text.indexOf("\n" + section + "\n");
            assertThat(index).as(section).isGreaterThan(previous);
            previous = index;
        }
        assertThat(text).contains("- " + spec.learningObjectives().getFirst())
                .contains("- " + spec.grammarRules().getFirst())
                .contains("- " + spec.constraints().allowed().getFirst())
                .contains("- " + spec.constraints().forbidden().getFirst());
    }

    @Test
    void shouldRenderExamplesWithNoteInBracketsAndWithoutNoteAsPlainText() {
        var spec = new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json")
                .topicSpec("present-simple").orElseThrow();

        var text = TopicSpecRenderer.render(spec);

        assertThat(text).contains("- Example 1. (note)");
    }

    @Test
    void shouldRenderCommonErrorsWithArrowAndExplanation() {
        var spec = CATALOG.topicSpec("present-simple").orElseThrow();
        var error = spec.commonErrors().getFirst();

        var text = TopicSpecRenderer.render(spec);

        assertThat(text).contains("- \"" + error.incorrect() + "\" -> \"" + error.correct() + "\" ("
                + error.explanation() + ")");
    }

    @Test
    void shouldNotRenderAnswerMustNotMatchPatternsBecauseTheyAreForTheValidatorOnly() {
        var spec = CATALOG.topicSpec("present-simple").orElseThrow();
        assertThat(spec.constraints().answerMustNotMatch()).isNotEmpty();

        var text = TopicSpecRenderer.render(spec);

        assertThat(text).doesNotContain("^(?").doesNotContain("(?i)");
    }
}
