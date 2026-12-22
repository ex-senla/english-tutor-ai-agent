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
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T-P4-01 / AC-V1: минимум один негатив на каждую из 10 проверок и каждый код нарушения (кроме
 * {@code INVALID_RESPONSE} — код разбора, покрыт {@code ExerciseDraftServiceTest}); позитивный случай и
 * поведение «своей темы» без regex.
 */
class ExerciseValidatorTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final TopicSpecification PRESENT_SIMPLE = CATALOG.topicSpec("present-simple").orElseThrow();

    private static final ExerciseGenerationProperties PROPERTIES = new ExerciseGenerationProperties();

    private final ExerciseValidator validator = validator();

    private static ExerciseValidator validator() {
        var contracts = new ExerciseTypeContracts(List.of(new GapFillContract(), new MultipleChoiceContract()));
        return new ExerciseValidator(contracts, PROPERTIES);
    }

    private ValidationReport gapFill(List<CandidateItem> items, int count) {
        return validator.validate(ExerciseType.FILL_IN_THE_BLANK, items, PRESENT_SIMPLE, CefrLevel.B1, count);
    }

    private ValidationReport multipleChoice(List<CandidateItem> items, int count) {
        return validator.validate(ExerciseType.MULTIPLE_CHOICE, items, PRESENT_SIMPLE, CefrLevel.B1, count);
    }

    private static CandidateItem gf(String sentence, String answer) {
        return new CandidateItem(sentence, List.of(), answer);
    }

    private static CandidateItem mc(List<String> options, String answer) {
        return new CandidateItem("She ___ to work every day.", options, answer);
    }

    private static List<ViolationCode> codes(ValidationReport report) {
        return report.violations().stream().map(Violation::code).toList();
    }

    /** Предложение ровно из {@code contentWords} знаменательных слов (пропуск и подсказка не считаются). */
    private static String sentenceWithWords(int contentWords) {
        var sb = new StringBuilder("___ (go)");
        for (var i = 0; i < contentWords - 1; i++) {
            sb.append(" word");
        }
        sb.append(" home.");
        return sb.toString();
    }

    /** Ответы-заполнители для неповторяющихся пунктов теста дублей. */
    private static final String[] DISTINCT_ANSWERS = {"walks",
            "runs",
            "eats",
            "reads",
            "sings",
            "writes"};

    /**
     * {@code total} пунктов с разными предложениями: ответ {@code goes} ровно {@code repeated} раз, остальные
     * уникальны.
     */
    private static List<CandidateItem> itemsWithRepeatedAnswer(int total, int repeated) {
        var items = new ArrayList<CandidateItem>();
        for (var i = 0; i < total; i++) {
            var answer = i < repeated ? "goes" : DISTINCT_ANSWERS[i - repeated];
            items.add(gf("She ___ (go) to place number " + (i + 1) + ".", answer));
        }
        return items;
    }

    // ------------------------------------------------------------------ positive

    @Test
    void shouldAcceptValidGapFill() {
        var items = List.of(gf("She ___ (go) to work every day.", "goes"),
                gf("___ your brother like pizza?", "Does"));

        assertThat(gapFill(items, 2).ok()).isTrue();
    }

    @Test
    void shouldAcceptValidMultipleChoice() {
        var items = List.of(mc(List.of("go", "goes", "going", "gone"), "goes"));

        assertThat(multipleChoice(items, 1).ok()).isTrue();
    }

    @Test
    void shouldNotApplyTopicRegexForCustomTopic() {
        var items = List.of(gf("She ___ (go) to work tomorrow.", "will go"));

        // «своя тема»: спецификации нет — TOPIC_MISMATCH не проверяется, остальное проходит
        var report = validator.validate(ExerciseType.FILL_IN_THE_BLANK, items, null, CefrLevel.B1, 1);

        assertThat(report.ok()).isTrue();
    }

    // ------------------------------------------------------------------ 1. structure / 2. fields / 3. count

    @Test
    void shouldRejectEmptyItems() {
        assertThat(codes(gapFill(List.of(), 5))).containsExactly(ViolationCode.EMPTY_ITEMS);
    }

    @Test
    void shouldRejectWrongCount() {
        assertThat(codes(gapFill(List.of(gf("She ___ (go) to work.", "goes")), 2)))
                .contains(ViolationCode.WRONG_COUNT);
    }

    @Test
    void shouldRejectBlankSentenceAndAnswer() {
        var report = gapFill(List.of(gf("   ", "")), 1);

        assertThat(codes(report)).contains(ViolationCode.MISSING_FIELD);
        assertThat(report.messages()).anyMatch(message -> message.contains("sentence is blank"))
                .anyMatch(message -> message.contains("answer is blank"));
    }

    // ------------------------------------------------------------------ 4. type / blank / hint

    @Test
    void shouldRejectOptionsInGapFill() {
        var items = List.of(new CandidateItem("She ___ (go) to work.", List.of("goes"), "goes"));

        assertThat(codes(gapFill(items, 1))).contains(ViolationCode.TYPE_MISMATCH);
    }

    @Test
    void shouldRejectWrongBlankCount() {
        assertThat(codes(gapFill(List.of(gf("She goes to work.", "goes")), 1)))
                .contains(ViolationCode.BLANK_COUNT);
    }

    @Test
    void shouldRejectMissingHintForContentAnswer() {
        assertThat(codes(gapFill(List.of(gf("She ___ to work every day.", "goes")), 1)))
                .contains(ViolationCode.HINT_MISSING);
    }

    @Test
    void shouldRejectHintInMultipleChoice() {
        var items = List.of(new CandidateItem("She ___ (go) to work.", List.of("go", "goes", "going", "gone"),
                "goes"));

        assertThat(codes(multipleChoice(items, 1))).contains(ViolationCode.HINT_FORBIDDEN);
    }

    @Test
    void shouldRejectAnswerWithSlash() {
        assertThat(codes(gapFill(List.of(gf("She ___ (go) to work.", "go/goes")), 1)))
                .contains(ViolationCode.ANSWER_INVALID);
    }

    // ------------------------------------------------------------------ 5. answers (MC)

    @Test
    void shouldRejectMultipleChoiceAnswerNotInOptions() {
        assertThat(codes(multipleChoice(List.of(mc(List.of("go", "went", "gone", "going"), "came")), 1)))
                .contains(ViolationCode.ANSWER_NOT_IN_OPTIONS);
    }

    // ------------------------------------------------------------------ 6. duplicates

    @Test
    void shouldRejectDuplicateSentences() {
        var items = List.of(gf("She ___ (go) to work every day.", "goes"),
                gf("She ___ (go) to work every day.", "goes"));

        assertThat(codes(gapFill(items, 2))).contains(ViolationCode.DUPLICATE_SENTENCE);
    }

    @Test
    void shouldRejectTooManyDuplicateAnswers() {
        var items = List.of(gf("She ___ (go) to work every day.", "goes"),
                gf("He ___ (go) to work every morning.", "goes"),
                gf("They ___ (go) to work every night.", "goes"));

        assertThat(codes(gapFill(items, 3))).contains(ViolationCode.DUPLICATE_ANSWER);
    }

    @Test
    void shouldAllowDuplicateAnswerWithinLimit() {
        var items = List.of(gf("She ___ (go) to work every day.", "goes"),
                gf("He ___ (go) to work every morning.", "goes"));

        assertThat(codes(gapFill(items, 2))).doesNotContain(ViolationCode.DUPLICATE_ANSWER);
    }

    @Test
    void shouldNotCountFunctionWordAnswersAsDuplicates() {
        var items = List.of(gf("I saw ___ dog in the park.", "a"),
                gf("She is ___ engineer.", "an"),
                gf("He bought ___ book yesterday.", "a"),
                gf("They live in ___ old house.", "an"),
                gf("We need ___ umbrella today.", "an"));

        assertThat(codes(gapFill(items, 5))).doesNotContain(ViolationCode.DUPLICATE_ANSWER);
    }

    // ------------------------------------------------------------------ 7. empty/short sentences

    @Test
    void shouldRejectTooShortSentence() {
        assertThat(codes(gapFill(List.of(gf("She ___ (go) fast.", "goes")), 1)))
                .contains(ViolationCode.SENTENCE_TOO_SHORT);
    }

    @Test
    void shouldRejectSentenceWithoutPunctuation() {
        assertThat(codes(gapFill(List.of(gf("She ___ (go) to work", "goes")), 1)))
                .contains(ViolationCode.SENTENCE_NO_PUNCTUATION);
    }

    @Test
    void shouldRejectNonEnglishSentence() {
        assertThat(codes(gapFill(List.of(gf("She ___ (go) на работу.", "goes")), 1)))
                .contains(ViolationCode.NON_ENGLISH);
    }

    // ------------------------------------------------------------------ 8. topic

    @Test
    void shouldRejectForeignAnswerForm() {
        var report = gapFill(List.of(gf("She ___ (go) to work tomorrow.", "will go")), 1);

        assertThat(codes(report)).contains(ViolationCode.TOPIC_MISMATCH);
        assertThat(report.messages()).anyMatch(message -> message.contains("will go"));
    }

    // ------------------------------------------------------------------ 9. level

    @Test
    void shouldRejectSentenceAboveCefrWordLimit() {
        var items = List.of(gf("She ___ (go) to work in the morning before the sun rises over the hills and fields.",
                "goes"));
        var report = validator.validate(ExerciseType.FILL_IN_THE_BLANK, items, PRESENT_SIMPLE, CefrLevel.A1, 1);

        assertThat(codes(report)).contains(ViolationCode.LEVEL_TOO_COMPLEX);
    }

    @Test
    void shouldAcceptSentenceAtCefrWordLimit() {
        // A1 = 10 слов (без пропуска и подсказки): ровно 10 знаменательных слов проходит
        var items = List.of(gf("I ___ (walk) home then cook and read and sleep every day.", "walk"));
        var report = validator.validate(ExerciseType.FILL_IN_THE_BLANK, items, PRESENT_SIMPLE, CefrLevel.A1, 1);

        assertThat(codes(report)).doesNotContain(ViolationCode.LEVEL_TOO_COMPLEX);
    }

    /** F-QA-1: граница лимита слов по каждому из 6 уровней CEFR (ровно лимит — ок, +1 — отказ). */
    @ParameterizedTest
    @EnumSource(CefrLevel.class)
    void shouldRejectSentenceOnlyAboveCefrWordLimitForEveryLevel(CefrLevel level) {
        var limit = PROPERTIES.maxSentenceWords(level);

        var atLimit = validator.validate(ExerciseType.FILL_IN_THE_BLANK,
                List.of(gf(sentenceWithWords(limit), "go")), PRESENT_SIMPLE, level, 1);
        var aboveLimit = validator.validate(ExerciseType.FILL_IN_THE_BLANK,
                List.of(gf(sentenceWithWords(limit + 1), "go")), PRESENT_SIMPLE, level, 1);

        assertThat(codes(atLimit)).doesNotContain(ViolationCode.LEVEL_TOO_COMPLEX);
        assertThat(codes(aboveLimit)).contains(ViolationCode.LEVEL_TOO_COMPLEX);
    }

    /** F-QA-2: граница дублей ответа {@code max(2, ceil(0.4·n))} при n=5/6. */
    @ParameterizedTest
    @ValueSource(ints = {5,
            6})
    void shouldRejectDuplicateAnswerOnlyAboveCeilThreshold(int total) {
        var allowed = Math.max(2, (int) Math.ceil(0.4 * total));

        assertThat(codes(gapFill(itemsWithRepeatedAnswer(total, allowed), total)))
                .doesNotContain(ViolationCode.DUPLICATE_ANSWER);
        assertThat(codes(gapFill(itemsWithRepeatedAnswer(total, allowed + 1), total)))
                .contains(ViolationCode.DUPLICATE_ANSWER);
    }

    // ------------------------------------------------------------------ 10. ambiguity (MC)

    @Test
    void shouldRejectEquivalentMultipleChoiceOptions() {
        var items = List.of(mc(List.of("doesn't", "does not", "don't", "do not"), "doesn't"));

        assertThat(codes(multipleChoice(items, 1))).contains(ViolationCode.AMBIGUOUS_OPTIONS);
    }

    // ------------------------------------------------------------------ all violations collected

    @Test
    void shouldCollectAllViolationsAtOnce() {
        var items = List.of(gf("She ___ to work.", "goes"), gf("She ___ to work.", "goes"));

        var report = gapFill(items, 2);

        // HINT_MISSING (нет подсказки) + WRONG_COUNT? нет, count=2 == size. Дубликаты + HINT_MISSING собраны сразу
        assertThat(codes(report)).contains(ViolationCode.HINT_MISSING, ViolationCode.DUPLICATE_SENTENCE);
    }
}
