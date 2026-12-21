package com.hydroyura.eta.exercise.domain.topic;

import com.hydroyura.eta.exercise.domain.topic.TopicSpecification.CommonError;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification.Example;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification.GenerationConstraints;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TopicSpecificationTest {

    private static final List<String> OBJECTIVES = List.of("Objective one.", "Objective two.");

    private static final List<String> RULES = List.of("Rule one.", "Rule two.", "Rule three.");

    private static final List<Example> EXAMPLES = List.of(new Example("One.", null), new Example("Two.", "note"),
            new Example("Three.", null), new Example("Four.", null));

    private static final List<CommonError> ERRORS = List.of(new CommonError("Wrong 1.", "Right 1.", "Why 1."),
            new CommonError("Wrong 2.", "Right 2.", "Why 2."));

    private static final GenerationConstraints CONSTRAINTS = new GenerationConstraints(List.of("allowed"),
            List.of("forbidden"), List.of());

    private static TopicSpecification spec(Map<CefrLevel, String> levelScope) {
        return new TopicSpecification("present-simple", "Description.", OBJECTIVES, RULES, EXAMPLES, ERRORS,
                CONSTRAINTS, levelScope);
    }

    @Test
    void shouldBuildValidSpecificationAndKeepLevelScopeSorted() {
        var spec = spec(Map.of(CefrLevel.B1, "b1", CefrLevel.A1, "a1", CefrLevel.A2, "a2"));

        assertThat(spec.levelScope().keySet()).containsExactly(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1);
    }

    @Test
    void shouldAllowEmptyLevelScopeForSingleLevelTopics() {
        assertThat(spec(Map.of()).levelScope()).isEmpty();
        assertThat(spec(Map.of()).scopeFor(CefrLevel.A1)).isEmpty();
    }

    @Test
    void shouldReturnScopeOfExactLevel() {
        var spec = spec(Map.of(CefrLevel.A1, "a1", CefrLevel.B1, "b1"));

        assertThat(spec.scopeFor(CefrLevel.B1)).contains("b1");
    }

    @Test
    void shouldFallBackToNearestLowerDefinedLevel() {
        var spec = spec(Map.of(CefrLevel.A1, "a1", CefrLevel.B1, "b1"));

        assertThat(spec.scopeFor(CefrLevel.A2)).contains("a1");
        assertThat(spec.scopeFor(CefrLevel.C2)).contains("b1");
    }

    @Test
    void shouldFallBackToMinimalLevelWhenNothingBelow() {
        var spec = spec(Map.of(CefrLevel.B1, "b1", CefrLevel.B2, "b2"));

        assertThat(spec.scopeFor(CefrLevel.A1)).contains("b1");
    }

    @Test
    void shouldRejectTooFewObjectives() {
        assertThatThrownBy(() -> new TopicSpecification("present-simple", "Description.", List.of("one"), RULES,
                EXAMPLES, ERRORS, CONSTRAINTS, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("learningObjectives");
    }

    @Test
    void shouldRejectTooFewRules() {
        assertThatThrownBy(() -> new TopicSpecification("present-simple", "Description.", OBJECTIVES,
                List.of("one", "two"), EXAMPLES, ERRORS, CONSTRAINTS, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("grammarRules");
    }

    @Test
    void shouldRejectTooFewExamplesAndErrors() {
        assertThatThrownBy(() -> new TopicSpecification("present-simple", "Description.", OBJECTIVES, RULES,
                EXAMPLES.subList(0, 3), ERRORS, CONSTRAINTS, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("examples");
        assertThatThrownBy(() -> new TopicSpecification("present-simple", "Description.", OBJECTIVES, RULES,
                EXAMPLES, ERRORS.subList(0, 1), CONSTRAINTS, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("commonErrors");
    }

    @Test
    void shouldRejectBlankDescriptionAndBlankListItems() {
        assertThatThrownBy(() -> new TopicSpecification("present-simple", " ", OBJECTIVES, RULES, EXAMPLES, ERRORS,
                CONSTRAINTS, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("description");
        assertThatThrownBy(() -> new TopicSpecification("present-simple", "Description.",
                List.of("fine", " "), RULES, EXAMPLES, ERRORS, CONSTRAINTS, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("learningObjectives");
    }

    @Test
    void shouldRejectBlankLevelScopeText() {
        assertThatThrownBy(() -> spec(Map.of(CefrLevel.A1, " ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("levelScope.A1");
    }

    @Test
    void shouldKeepListsImmutable() {
        var spec = spec(Map.of());

        assertThatThrownBy(() -> spec.learningObjectives().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> spec.levelScope().put(CefrLevel.A1, "x"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void constraintsShouldRequireAllowedAndForbidden() {
        assertThatThrownBy(() -> new GenerationConstraints(List.of(), List.of("f"), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("allowed");
        assertThatThrownBy(() -> new GenerationConstraints(List.of("a"), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("forbidden");
    }

    @Test
    void commonErrorAndExampleShouldRejectBlankFields() {
        assertThatThrownBy(() -> new Example(" ", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CommonError("a", "b", " ")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "^was$",
            "(?i)^was$",
            "(?i)^(?:am|is)(?:\\s.*)?$",
            "^(?!(?:sing|ring)$)\\w+ing$",
            "^(?:a|b)$",
            "^[|]x$",
            "^a\\|b$"})
    void shouldCompileAnchoredPatterns(String regex) {
        assertThat(GenerationConstraints.compileAnchored(List.of(regex))).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"was",
            "^was",
            "was$",
            "(?i)\\b\\w+ing$",
            "(?i)was",
            "^cost\\$",
            "^a|b$",
            "(?i)^a$|^b$"})
    void shouldRejectUnanchoredPatterns(String regex) {
        assertThatThrownBy(() -> GenerationConstraints.compileAnchored(List.of(regex)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("start with ^ and end with $");
    }

    @Test
    void shouldRejectUncompilablePattern() {
        assertThatThrownBy(() -> GenerationConstraints.compileAnchored(List.of("(?i)^(unclosed$")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not compile");
    }

    @Test
    void forbidsShouldApplyAnyPatternToWholeAnswer() {
        var constraints = new GenerationConstraints(List.of("a"), List.of("f"),
                GenerationConstraints.compileAnchored(List.of("(?i)^(?:was|were)(?:\\s.*)?$")));

        assertThat(constraints.forbids("Was")).isTrue();
        assertThat(constraints.forbids("were going")).isTrue();
        assertThat(constraints.forbids("washes")).isFalse();
        assertThat(constraints.forbids("goes")).isFalse();
    }

    @Test
    void forbidsShouldBeFalseWithoutPatterns() {
        assertThat(CONSTRAINTS.forbids("anything")).isFalse();
    }
}
