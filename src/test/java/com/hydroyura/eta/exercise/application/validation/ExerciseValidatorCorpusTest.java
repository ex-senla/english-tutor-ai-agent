package com.hydroyura.eta.exercise.application.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.GapFillContract;
import com.hydroyura.eta.exercise.application.type.MultipleChoiceContract;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * T-P4-02 / R6: позитивный корпус корректных наборов для 12 опубликованных тем × 2 типа проходит без
 * нарушений. Защищает от ложных отказов детерминированных правил (особенно {@code answerMustNotMatch}):
 * ответы-«ловушки шаблонов» ({@code sing}/{@code bring}/{@code ring}/{@code swing}/{@code wing}) и ответы в
 * стиле LLM (стяжения, заглавная первая буква) не должны отбраковываться.
 */
class ExerciseValidatorCorpusTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final ExerciseValidator VALIDATOR = validator();

    private static ExerciseValidator validator() {
        var properties = new ExerciseGenerationProperties();
        var contracts = new ExerciseTypeContracts(List.of(new GapFillContract(), new MultipleChoiceContract()));
        return new ExerciseValidator(contracts, properties);
    }

    static List<String> publishedSlugs() {
        return CATALOG.visibleLeaves().stream().map(GrammarTopic::slug).sorted().toList();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void gapFillSetsShouldPassValidationWithoutViolations(String slug) {
        var spec = CATALOG.topicSpec(slug).orElseThrow();
        var items = gapFillItems(validAnswers(slug));

        var report = VALIDATOR.validate(ExerciseType.FILL_IN_THE_BLANK, items, spec, CefrLevel.B1, items.size());

        assertThat(report.violations()).as("gap fill corpus of %s", slug).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void multipleChoiceSetsShouldPassValidationWithoutViolations(String slug) {
        var spec = CATALOG.topicSpec(slug).orElseThrow();
        var items = multipleChoiceItems(validAnswers(slug));

        var report = VALIDATOR.validate(ExerciseType.MULTIPLE_CHOICE, items, spec, CefrLevel.B1, items.size());

        assertThat(report.violations()).as("multiple choice corpus of %s", slug).isEmpty();
    }

    // ------------------------------------------------------------------ helpers

    /** Строит валидный Gap Fill: подсказка-лемма = сам ответ (семантика леммы валидатором не проверяется). */
    private static List<CandidateItem> gapFillItems(List<String> answers) {
        var items = new ArrayList<CandidateItem>();
        for (var i = 0; i < answers.size(); i++) {
            var answer = answers.get(i);
            var sentence = "In lesson number " + (i + 1) + " the learners often ___ (" + answer + ") this form.";
            items.add(new CandidateItem(sentence, List.of(), answer));
        }
        return items;
    }

    private static List<CandidateItem> multipleChoiceItems(List<String> answers) {
        var items = new ArrayList<CandidateItem>();
        for (var i = 0; i < answers.size(); i++) {
            var answer = answers.get(i);
            var options = List.of(answer, "distractor a" + (i + 1), "distractor b" + (i + 1),
                    "distractor c" + (i + 1));
            var sentence = "In lesson number " + (i + 1) + " the learners ___ this form.";
            items.add(new CandidateItem(sentence, options, answer));
        }
        return items;
    }

    /** Первые ответы «верных форм» из корпуса темы (ловушки шаблонов включены в корпус методистом). */
    private static List<String> validAnswers(String slug) {
        var path = "/exercise/topics/answer-corpus/" + slug + ".txt";
        try (var in = ExerciseValidatorCorpusTest.class.getResourceAsStream(path)) {
            assertThat(in).as("answer corpus %s", path).isNotNull();
            var valid = new ArrayList<String>();
            new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> line.startsWith("+ "))
                    .map(line -> line.substring(2).trim())
                    .filter(answer -> !answer.isBlank())
                    .filter(answer -> !answer.contains("/") && !answer.contains(" or ") && !answer.contains("("))
                    .filter(answer -> answer.split("\\s+").length <= 4)
                    .forEach(answer -> {
                        if (valid.size() < 5
                                && valid.stream().noneMatch(existing -> AnswerNormalizer.normalize(existing)
                                        .equals(AnswerNormalizer.normalize(answer)))) {
                            valid.add(answer);
                        }
                    });
            assertThat(valid).as("valid distinct answers of %s", slug).hasSizeGreaterThanOrEqualTo(2);
            return valid;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
