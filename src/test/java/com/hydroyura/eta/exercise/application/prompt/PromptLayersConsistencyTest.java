package com.hydroyura.eta.exercise.application.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContract;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.OpenClozeContract;
import com.hydroyura.eta.exercise.application.type.SentenceTransformationContract;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * T-P3-05 / AC-P3, P4, P5: слои промпта непротиворечивы. Core не содержит правил типа, файлы типов не повторяют
 * Core, слой темы не знает о типах/плейсхолдерах/формате; обязательные инструкции issue §7 закреплены
 * (pins) в соответствующих слоях. Файлы правил детерминированного типа не существует.
 */
class PromptLayersConsistencyTest {

    private static final ExerciseTypeContracts CONTRACTS = ExerciseLlmFixtures.allContracts();

    private static final PromptResources RESOURCES = new PromptResources(CONTRACTS);

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    /** Ключевые фразы Core: файлы типов не должны их повторять (общие правила живут в одном месте). */
    private static final List<String> CORE_KEY_PHRASES = List.of(
            "You are an experienced English teacher",
            "Never invent rules",
            "established, standard English grammar",
            "Practise exactly one grammar target",
            "Remove any context in which a second answer",
            "Vocabulary is context only",
            "No markdown, no commentary",
            "CEFR level or easier",
            "Produce exactly the requested number of items");

    private static final Pattern TYPE_WORDS = Pattern.compile(
            "fill[- ]in|fill in the blank|gap fill|multiple[- ]choice|\\boptions?\\b|distractor|\\(lemma\\)|lemma",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z_][\\w.]*}");

    private static final List<String> NEW_TYPE_NAMES = List.of("open cloze", "sentence transformation", "matching");

    static Stream<ExerciseTypeContract> llmContracts() {
        return CONTRACTS.all().stream().filter(ExerciseTypeContract::usesLlm);
    }

    // ------------------------------------------------------------------ Core

    @Test
    void coreShouldNotMentionExerciseTypesOptionsOrHints() {
        assertThat(RESOURCES.core()).doesNotContainIgnoringCase("FILL").doesNotContainIgnoringCase("MULTIPLE")
                .doesNotContainIgnoringCase("option").doesNotContain("(lemma)").doesNotContainIgnoringCase("lemma")
                .doesNotContainIgnoringCase("distractor").doesNotContainIgnoringCase("bracket");
        assertThat(PLACEHOLDER.matcher(RESOURCES.core()).find()).isFalse();
        assertThat(RESOURCES.core()).doesNotContain("{").doesNotContain("}");
    }

    @Test
    void corePinsTheMandatoryGeneralInstructions() {
        var core = RESOURCES.core();

        assertThat(core)
                .as("role").contains("You are an experienced English teacher")
                .as("teaching method").contains("Method").contains("force the learner to apply the target grammar rule")
                .as("CEFR").contains("CEFR level or easier")
                .as("natural language").contains("natural, idiomatic modern English")
                .as("personalisation").contains("Personalisation").contains("Vocabulary is context only")
                .as("complexity limit").contains("sentence length limit")
                .as("quality").contains("Quality").contains("exactly one correct answer")
                .as("strict format").contains("ONE JSON object").contains("No markdown")
                .as("no invented rules").contains("Never invent rules");
    }

    // ------------------------------------------------------------------ Type layer

    @ParameterizedTest
    @MethodSource("llmContracts")
    void typeRulesShouldNotRepeatCoreKeyPhrases(ExerciseTypeContract contract) {
        var rules = RESOURCES.typeRules(contract.type());

        for (var phrase : CORE_KEY_PHRASES) {
            assertThat(rules).as("type %s repeats core phrase '%s'", contract.type(), phrase)
                    .doesNotContainIgnoringCase(phrase);
        }
    }

    @Test
    void deterministicTypeHasNoPromptRules() {
        assertThat(CONTRACTS.forType(ExerciseType.MATCHING).usesLlm()).isFalse();
        assertThat(CONTRACTS.forType(ExerciseType.MATCHING).promptResource()).isEmpty();
        assertThatThrownBy(() -> RESOURCES.typeRules(ExerciseType.MATCHING))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MATCHING");
    }

    @Test
    void gapFillRulesShouldRequireHintAndForbidOptionsWithoutMultipleChoiceVocabulary() {
        var rules = RESOURCES.typeRules(ExerciseType.FILL_IN_THE_BLANK);

        assertThat(rules).doesNotContainIgnoringCase("distractor").doesNotContainIgnoringCase("four options")
                .doesNotContainIgnoringCase("FOUR different options");
        assertThat(rules)
                .as("one blank").contains("exactly ONE blank")
                .as("hint for content words").contains("base word in brackets")
                .as("no hint for function words").contains("do NOT use brackets")
                .as("unambiguity").contains("exactly one correct answer")
                .as("expected answer format").contains("\"answer\" is exactly the text that fills the blank")
                .as("no options").contains("Do not provide options");
    }

    @Test
    void multipleChoiceRulesShouldForbidHintAndDescribeOptionsAndDistractors() {
        var rules = RESOURCES.typeRules(ExerciseType.MULTIPLE_CHOICE);

        assertThat(rules).doesNotContainIgnoringCase("lemma").doesNotContain("base word in brackets");
        assertThat(rules)
                .as("one blank").contains("exactly ONE blank")
                .as("no hint by form").contains("Write no hint")
                .as("four options").contains("exactly FOUR different options")
                .as("one correct").contains("Exactly ONE is correct")
                .as("distractors are typical errors").contains("typical learner errors")
                .as("expected answer check").contains("exact text of the correct option");
    }

    @Test
    void openClozeRulesShouldDescribeHintlessBlankAndCanonicalAnswer() {
        var rules = RESOURCES.typeRules(ExerciseType.OPEN_CLOZE);

        assertThat(rules)
                .as("one blank").contains("exactly ONE blank")
                .as("hint forbidden").contains("no parentheses")
                .as("answer length").contains("at most three words")
                .as("single canonical answer").contains("canonical answer")
                .as("no choices").contains("Do not attach a list of choices");
        assertThat(TYPE_WORDS.matcher(rules).find()).as("banned type vocabulary").isFalse();
    }

    @Test
    void sentenceTransformationRulesShouldDescribeTaskColonAndFullSentence() {
        var rules = RESOURCES.typeRules(ExerciseType.SENTENCE_TRANSFORMATION);

        assertThat(rules)
                .as("convention").contains("colon")
                .as("original sentence").contains("original sentence")
                .as("answer length").contains("at least two words")
                .as("single version").contains("single version")
                .as("no blank").contains("no three underscores");
        assertThat(TYPE_WORDS.matcher(rules).find()).as("banned type vocabulary").isFalse();
    }

    @ParameterizedTest
    @MethodSource("llmContracts")
    void typeRulesShouldNotNameNewExerciseTypes(ExerciseTypeContract contract) {
        if (!(contract instanceof OpenClozeContract) && !(contract instanceof SentenceTransformationContract)) {
            return;
        }
        var rules = RESOURCES.typeRules(contract.type()).toLowerCase(Locale.ROOT);

        for (var name : NEW_TYPE_NAMES) {
            assertThat(rules).as("type file %s names a type", contract.type()).doesNotContain(name);
        }
    }

    @Test
    void newTypeRulesShouldNotMentionCatalogTopics() {
        for (var type : List.of(ExerciseType.OPEN_CLOZE, ExerciseType.SENTENCE_TRANSFORMATION)) {
            var rules = RESOURCES.typeRules(type).toLowerCase(Locale.ROOT);
            for (var node : CATALOG.allNodes()) {
                var name = node.name().toLowerCase(Locale.ROOT);
                assertThat(containsPhrase(rules, name))
                        .as("type %s mentions catalog topic '%s'", type, node.name()).isFalse();
                assertThat(containsPhrase(rules, node.slug()))
                        .as("type %s mentions catalog slug '%s'", type, node.slug()).isFalse();
            }
        }
    }

    // ------------------------------------------------------------------ Topic layer

    @Test
    void topicLayerShouldNotMentionTypesPlaceholdersFormatOrCoreRules() {
        for (var topic : CATALOG.visibleLeaves()) {
            var rendered = TopicSpecRenderer.render(CATALOG.topicSpec(topic.slug()).orElseThrow());

            assertThat(TYPE_WORDS.matcher(rendered).find()).as("exercise type vocabulary in topic " + topic.slug())
                    .isFalse();
            assertThat(rendered).as(topic.slug()).doesNotContain("{").doesNotContain("}")
                    .doesNotContainIgnoringCase("json");
            assertThat(PLACEHOLDER.matcher(rendered).find()).isFalse();
            for (var phrase : CORE_KEY_PHRASES) {
                assertThat(rendered.toLowerCase(Locale.ROOT)).as("topic %s repeats core rule", topic.slug())
                        .doesNotContain(phrase.toLowerCase(Locale.ROOT));
            }
        }
    }

    private static boolean containsPhrase(String text, String phrase) {
        if (phrase.isBlank()) {
            return false;
        }
        var pattern = Pattern.compile("(?<![a-z0-9])" + Pattern.quote(phrase) + "(?![a-z0-9])");
        return pattern.matcher(text).find();
    }
}
