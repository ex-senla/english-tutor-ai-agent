package com.hydroyura.eta.exercise.application.validation;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.FunctionWords;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Детерминированная валидация результата генерации (issue #166, 10 проверок): общий конвейер
 * (структура, количество, дубликаты, пустые/короткие предложения, {@code answerMustNotMatch} темы,
 * длина по CEFR) + правила типа из {@code ExerciseTypeContract}. Не зависит от LLM-вендора и не
 * импортирует {@code org.springframework.ai} (AC-V6).
 *
 * <p>Нарушения собираются сразу (не fail-first); сообщения детерминированы и англоязычны — они
 * попадают в блок «предыдущая попытка» повторного запроса.</p>
 */
public class ExerciseValidator {

    private static final String BLANK = "___";

    private final ExerciseTypeContracts contracts;

    private final ExerciseGenerationProperties properties;

    public ExerciseValidator(ExerciseTypeContracts contracts, ExerciseGenerationProperties properties) {
        this.contracts = Objects.requireNonNull(contracts, "contracts must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    /**
     * Проверяет разобранные пункты.
     *
     * @param topicSpec спецификация темы каталога для проверки {@code answerMustNotMatch}; {@code null}
     *                  для «своей темы» (проверка темы не выполняется)
     * @param level     уровень CEFR ученика для проверки длины предложения
     */
    public ValidationReport validate(ExerciseType type, List<CandidateItem> items, TopicSpecification topicSpec,
            CefrLevel level, int requestedCount) {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(items, "items must not be null");
        Objects.requireNonNull(level, "level must not be null");

        var contract = contracts.forType(type);
        var violations = new ArrayList<Violation>();

        if (items.isEmpty()) {
            violations.add(Violation.set(ViolationCode.EMPTY_ITEMS, "the response contains no items"));
            return ValidationReport.of(violations);
        }
        if (items.size() != requestedCount) {
            violations.add(Violation.set(ViolationCode.WRONG_COUNT,
                    "expected " + requestedCount + " items but found " + items.size()));
        }

        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            violations.addAll(checkRequiredFields(item, i));
            if (contract.validatesSentenceShape()) {
                violations.addAll(checkSentenceShape(item, i));
            }
            if (contract.validatesCefrLength()) {
                violations.addAll(checkLevel(item, i, level, contract.levelBasisSentence(item.sentence())));
            }
            violations.addAll(contract.validateItem(item, i));
            if (topicSpec != null) {
                violations.addAll(checkTopic(item, i, topicSpec));
            }
        }

        violations.addAll(checkDuplicates(items));
        violations.addAll(contract.validateSet(items));

        return ValidationReport.of(violations);
    }

    // ------------------------------------------------------------------ per-item common checks

    private static List<Violation> checkRequiredFields(CandidateItem item, int index) {
        var violations = new ArrayList<Violation>();
        if (item.sentence().isBlank()) {
            violations.add(Violation.of(ViolationCode.MISSING_FIELD, index, itemLabel(index) + "sentence is blank"));
        }
        if (item.answer().isBlank()) {
            violations.add(Violation.of(ViolationCode.MISSING_FIELD, index, itemLabel(index) + "answer is blank"));
        }
        return violations;
    }

    private static List<Violation> checkSentenceShape(CandidateItem item, int index) {
        var violations = new ArrayList<Violation>();
        var sentence = item.sentence();
        if (contentWordCount(sentence) < 3) {
            violations.add(Violation.of(ViolationCode.SENTENCE_TOO_SHORT, index,
                    itemLabel(index) + "the sentence is too short (fewer than 3 content words)"));
        }
        if (!endsWithSentencePunctuation(sentence)) {
            violations.add(Violation.of(ViolationCode.SENTENCE_NO_PUNCTUATION, index,
                    itemLabel(index) + "the sentence must end with '.', '?' or '!'"));
        }
        if (containsCyrillic(sentence)) {
            violations.add(Violation.of(ViolationCode.NON_ENGLISH, index,
                    itemLabel(index) + "the sentence must be in English (no Cyrillic)"));
        }
        return violations;
    }

    private List<Violation> checkLevel(CandidateItem item, int index, CefrLevel level, String levelBasisSentence) {
        var limit = properties.maxSentenceWords(level);
        var count = contentWordCount(levelBasisSentence);
        if (count <= limit) {
            return List.of();
        }
        return List.of(Violation.of(ViolationCode.LEVEL_TOO_COMPLEX, index,
                itemLabel(index) + "the sentence has " + count + " words, above the " + level
                        + " limit of " + limit));
    }

    private static List<Violation> checkTopic(CandidateItem item, int index, TopicSpecification topicSpec) {
        var answer = AnswerNormalizer.normalize(item.answer());
        if (!topicSpec.constraints().forbids(answer)) {
            return List.of();
        }
        return List.of(Violation.of(ViolationCode.TOPIC_MISMATCH, index,
                itemLabel(index) + "answer \"" + item.answer() + "\" is not allowed for this topic"));
    }

    // ------------------------------------------------------------------ set-level checks

    private static List<Violation> checkDuplicates(List<CandidateItem> items) {
        var violations = new ArrayList<Violation>();
        var sentences = new LinkedHashMap<String, List<Integer>>();
        var fills = new LinkedHashMap<String, List<Integer>>();
        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            sentences.computeIfAbsent(AnswerNormalizer.normalize(item.sentence()), k -> new ArrayList<>()).add(i);
            fills.computeIfAbsent(AnswerNormalizer.normalize(fill(item)), k -> new ArrayList<>()).add(i);
        }
        for (var entry : sentences.entrySet()) {
            if (entry.getValue().size() > 1) {
                violations.add(Violation.set(ViolationCode.DUPLICATE_SENTENCE,
                        describeItems(entry.getValue()) + ": duplicate sentences"));
            }
        }
        for (var entry : fills.entrySet()) {
            if (entry.getValue().size() > 1) {
                violations.add(Violation.set(ViolationCode.DUPLICATE_SENTENCE,
                        describeItems(entry.getValue()) + ": duplicate sentences after filling the blank"));
            }
        }
        violations.addAll(checkDuplicateAnswers(items));
        return violations;
    }

    private static List<Violation> checkDuplicateAnswers(List<CandidateItem> items) {
        var allowed = Math.max(2, (int) Math.ceil(0.4 * items.size()));
        var answers = new LinkedHashMap<String, List<Integer>>();
        for (var i = 0; i < items.size(); i++) {
            var answer = items.get(i).answer();
            if (FunctionWords.isFunctionWordAnswer(answer)) {
                // Служебные ответы (a/an, will, …) неизбежно повторяются в теме — не считаются дублями.
                continue;
            }
            answers.computeIfAbsent(AnswerNormalizer.normalize(answer), k -> new ArrayList<>()).add(i);
        }
        var violations = new ArrayList<Violation>();
        for (var entry : answers.entrySet()) {
            if (entry.getValue().size() > allowed) {
                violations.add(Violation.set(ViolationCode.DUPLICATE_ANSWER,
                        describeItems(entry.getValue()) + ": duplicate answer \"" + entry.getKey()
                                + "\" (at most " + allowed + " allowed)"));
            }
        }
        return violations;
    }

    private static String fill(CandidateItem item) {
        return item.sentence().replace(BLANK, item.answer());
    }

    // ------------------------------------------------------------------ helpers

    /** Число знаменательных слов предложения: пропуск {@code ___} и подсказка {@code (…)} не считаются. */
    static int contentWordCount(String sentence) {
        var text = sentence.replaceAll("\\([^)]*\\)", " ").replace(BLANK, " ");
        return (int) java.util.Arrays.stream(text.split("\\s+")).filter(token -> !token.isBlank()).count();
    }

    private static boolean endsWithSentencePunctuation(String sentence) {
        var trimmed = sentence.strip();
        if (trimmed.isEmpty()) {
            return false;
        }
        var last = trimmed.charAt(trimmed.length() - 1);
        return last == '.' || last == '?' || last == '!';
    }

    private static boolean containsCyrillic(String sentence) {
        return sentence.chars()
                .anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.CYRILLIC);
    }

    private static String itemLabel(int index) {
        return "item " + (index + 1) + ": ";
    }

    private static String describeItems(List<Integer> indices) {
        var labels = indices.stream().map(index -> Integer.toString(index + 1)).toList();
        if (labels.size() == 1) {
            return "item " + labels.getFirst();
        }
        var head = String.join(", ", labels.subList(0, labels.size() - 1));
        return "items " + head + " and " + labels.getLast();
    }
}
