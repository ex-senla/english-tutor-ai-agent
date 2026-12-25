package com.hydroyura.eta.exercise.application.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Issue #103: валидатор спрашивает применимость проверок у контракта (E-01…E-13). */
class ExerciseValidatorCapabilitiesTest {

    private final ExerciseTypeContracts contracts = ExerciseLlmFixtures.allContracts();

    private final ExerciseValidator validator = new ExerciseValidator(ExerciseLlmFixtures.allContracts(),
            new ExerciseGenerationProperties());

    private static final List<String> MATCHING_POOL = List.of("кот", "собака", "яблоко", "книга");

    private static List<CandidateItem> validMatching() {
        return List.of(
                new CandidateItem("cat", MATCHING_POOL, "кот"),
                new CandidateItem("dog", MATCHING_POOL, "собака"),
                new CandidateItem("apple", MATCHING_POOL, "яблоко"),
                new CandidateItem("book", MATCHING_POOL, "книга"));
    }

    private static List<ViolationCode> codes(ValidationReport report) {
        return report.violations().stream().map(Violation::code).toList();
    }

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void sentenceShapeShouldBeDisabledOnlyForMatching(ExerciseType type) {
        assertThat(contracts.forType(type).validatesSentenceShape()).isEqualTo(type != ExerciseType.MATCHING);
    }

    @ParameterizedTest
    @EnumSource(ExerciseType.class)
    void cefrLengthShouldBeDisabledOnlyForMatching(ExerciseType type) {
        assertThat(contracts.forType(type).validatesCefrLength()).isEqualTo(type != ExerciseType.MATCHING);
    }

    @Test
    void matchingShortWordsWithoutPunctuationShouldPassShapeAndLevelChecks() {
        var report = validator.validate(ExerciseType.MATCHING, validMatching(), null, CefrLevel.A1, 4);

        assertThat(report.ok()).isTrue();
    }

    @Test
    void matchingLongRussianTranslationsShouldNotTriggerLanguageOrLevelChecks() {
        var pool = List.of("очень длинный русский перевод первого слова", "собака", "яблоко", "книга");
        var items = List.of(
                new CandidateItem("cat", pool, "очень длинный русский перевод первого слова"),
                new CandidateItem("dog", pool, "собака"),
                new CandidateItem("apple", pool, "яблоко"),
                new CandidateItem("book", pool, "книга"));

        var report = validator.validate(ExerciseType.MATCHING, items, null, CefrLevel.A1, 4);

        assertThat(codes(report)).doesNotContain(ViolationCode.LEVEL_TOO_COMPLEX, ViolationCode.NON_ENGLISH,
                ViolationCode.SENTENCE_TOO_SHORT, ViolationCode.SENTENCE_NO_PUNCTUATION);
    }

    @Test
    void matchingMissingFieldsShouldBeReportedWithItemIndex() {
        var items = List.of(
                new CandidateItem(" ", MATCHING_POOL, ""),
                new CandidateItem("dog", MATCHING_POOL, "собака"),
                new CandidateItem("apple", MATCHING_POOL, "яблоко"),
                new CandidateItem("book", MATCHING_POOL, "книга"));

        var report = validator.validate(ExerciseType.MATCHING, items, null, CefrLevel.A1, 4);

        assertThat(codes(report)).contains(ViolationCode.MISSING_FIELD);
        assertThat(report.violations()).anyMatch(v -> v.code() == ViolationCode.MISSING_FIELD
                && Integer.valueOf(0).equals(v.itemIndex()));
    }

    @Test
    void matchingSetWithThreePairsShouldBeRejectedWithWrongCount() {
        var pool = List.of("кот", "собака", "яблоко");
        var items = List.of(
                new CandidateItem("cat", pool, "кот"),
                new CandidateItem("dog", pool, "собака"),
                new CandidateItem("apple", pool, "яблоко"));

        var report = validator.validate(ExerciseType.MATCHING, items, null, CefrLevel.A1, 3);

        assertThat(codes(report)).contains(ViolationCode.WRONG_COUNT);
    }

    @Test
    void matchingDuplicateWordsShouldBeRejected() {
        var pool = List.of("кот", "кошка", "собака", "яблоко");
        var items = List.of(
                new CandidateItem("cat", pool, "кот"),
                new CandidateItem("CAT", pool, "кошка"),
                new CandidateItem("dog", pool, "собака"),
                new CandidateItem("apple", pool, "яблоко"));

        var report = validator.validate(ExerciseType.MATCHING, items, null, CefrLevel.A1, 4);

        assertThat(codes(report)).contains(ViolationCode.DUPLICATE_SENTENCE);
    }

    @Test
    void matchingEquivalentOptionsShouldBeRejectedAsAmbiguous() {
        var pool = List.of("doesn't", "does not", "собака", "яблоко");
        var items = List.of(
                new CandidateItem("cat", pool, "doesn't"),
                new CandidateItem("dog", pool, "does not"),
                new CandidateItem("apple", pool, "собака"),
                new CandidateItem("book", pool, "яблоко"));

        var report = validator.validate(ExerciseType.MATCHING, items, null, CefrLevel.A1, 4);

        assertThat(codes(report)).contains(ViolationCode.AMBIGUOUS_OPTIONS);
    }

    @Test
    void matchingAnswerMissingInOptionsShouldBeRejected() {
        var pool = List.of("собака", "яблоко", "книга");
        var items = List.of(
                new CandidateItem("cat", pool, "кот"),
                new CandidateItem("dog", pool, "собака"),
                new CandidateItem("apple", pool, "яблоко"),
                new CandidateItem("book", pool, "книга"));

        var report = validator.validate(ExerciseType.MATCHING, items, null, CefrLevel.A1, 4);

        assertThat(codes(report)).contains(ViolationCode.ANSWER_NOT_IN_OPTIONS);
    }

    @Test
    void matchingWithoutTopicSpecShouldNotComputeTopicMismatch() {
        var report = validator.validate(ExerciseType.MATCHING, validMatching(), null, CefrLevel.A1, 4);

        assertThat(codes(report)).doesNotContain(ViolationCode.TOPIC_MISMATCH);
        assertThat(report.ok()).isTrue();
    }

    @Test
    void openClozeLevelShouldBeCheckedAgainstWholeSentence() {
        var items = List.of(new CandidateItem(
                "She ___ to school every single weekday morning before the sun rises over the hills.", List.of(),
                "walks"));

        var report = validator.validate(ExerciseType.OPEN_CLOZE, items, null, CefrLevel.A1, 1);

        assertThat(codes(report)).contains(ViolationCode.LEVEL_TOO_COMPLEX);
    }

    @Test
    void sentenceTransformationLongTaskWithShortOriginalShouldNotTriggerLevelCheck() {
        var items = List.of(new CandidateItem(
                "Rewrite the sentence so that it means the same using the prompted form: I go to school.", List.of(),
                "I went to school."));

        var report = validator.validate(ExerciseType.SENTENCE_TRANSFORMATION, items, null, CefrLevel.A1, 1);

        assertThat(codes(report)).doesNotContain(ViolationCode.LEVEL_TOO_COMPLEX);
    }

    @Test
    void sentenceTransformationLongOriginalShouldTriggerLevelCheck() {
        var items = List.of(new CandidateItem(
                "Rewrite the sentence: I go to school every single weekday morning before the sun rises over the hills.",
                List.of(), "I went to school."));

        var report = validator.validate(ExerciseType.SENTENCE_TRANSFORMATION, items, null, CefrLevel.A1, 1);

        assertThat(codes(report)).contains(ViolationCode.LEVEL_TOO_COMPLEX);
    }

    @Test
    void sentenceTransformationShouldKeepCommonSentenceShapeChecks() {
        var shortItem = new CandidateItem("Rewrite: go.", List.of(), "I went home.");
        var nonEnglish = new CandidateItem("Rewrite in English: Она идёт домой.", List.of(), "She goes home.");

        assertThat(codes(validator.validate(ExerciseType.SENTENCE_TRANSFORMATION, List.of(shortItem), null,
                CefrLevel.B1, 1))).contains(ViolationCode.SENTENCE_TOO_SHORT);
        assertThat(codes(validator.validate(ExerciseType.SENTENCE_TRANSFORMATION, List.of(nonEnglish), null,
                CefrLevel.B1, 1))).contains(ViolationCode.NON_ENGLISH);
    }

    @Test
    void openClozeShouldStillRequireRequestedCount() {
        var items = List.of(
                new CandidateItem("She ___ to school every morning.", List.of(), "walks"),
                new CandidateItem("He ___ apples every day.", List.of(), "eats"),
                new CandidateItem("They ___ football on Sundays.", List.of(), "play"),
                new CandidateItem("My sister ___ in the city.", List.of(), "works"));

        var report = validator.validate(ExerciseType.OPEN_CLOZE, items, null, CefrLevel.B1, 5);

        assertThat(codes(report)).contains(ViolationCode.WRONG_COUNT);
    }

    @Test
    void openClozeBlankAnswerShouldBeMissingFieldOnly() {
        var items = List.of(new CandidateItem("She ___ to school every morning.", List.of(), " "));

        var report = validator.validate(ExerciseType.OPEN_CLOZE, items, null, CefrLevel.B1, 1);

        assertThat(codes(report)).contains(ViolationCode.MISSING_FIELD)
                .doesNotContain(ViolationCode.ANSWER_INVALID);
    }
}
