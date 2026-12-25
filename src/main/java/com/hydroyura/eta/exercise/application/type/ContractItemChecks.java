package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.List;

/**
 * Общие проверки пункта для контрактов типов (#166 PR-5, F-3; #103): единственная реализация
 * {@code checkBlank} и {@code answerShape}, общая для нескольких контрактов (раньше дублировалась
 * в каждом контракте).
 */
final class ContractItemChecks {

    private ContractItemChecks() {
    }

    /** Ровно один пропуск {@code ___} в предложении, иначе {@code BLANK_COUNT}. */
    static List<Violation> checkBlank(CandidateItem item, int itemIndex) {
        var count = count(item.sentence(), "___");
        if (count == 1) {
            return List.of();
        }
        return List.of(Violation.of(ViolationCode.BLANK_COUNT, itemIndex,
                label(itemIndex) + "the sentence must contain exactly one \"___\" but found " + count));
    }

    /**
     * Форма ответа: не более {@code maxWords} слов и без альтернатив/маркеров ({@code /}, {@code " or "},
     * скобки, {@code ___}) — иначе {@code ANSWER_INVALID}. Пустой ответ не проверяется здесь
     * ({@code MISSING_FIELD} общего валидатора).
     */
    static List<Violation> answerShape(String answer, int maxWords, int itemIndex) {
        var violations = new ArrayList<Violation>();
        if (answer == null || answer.isBlank()) {
            return violations; // MISSING_FIELD — общая проверка
        }
        if (AnswerNormalizer.wordCount(answer) > maxWords) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label(itemIndex) + "the answer must be at most " + maxWords + " words"));
        }
        if (answer.contains("/")) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label(itemIndex) + "the answer must not contain '/'"));
        }
        if (answer.contains(" or ")) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label(itemIndex) + "the answer must not contain alternatives (' or ')"));
        }
        if (answer.contains("(") || answer.contains(")")) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label(itemIndex) + "the answer must not contain parentheses"));
        }
        if (answer.contains("___")) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label(itemIndex) + "the answer must not contain a blank"));
        }
        return violations;
    }

    static String label(int itemIndex) {
        return "item " + (itemIndex + 1) + ": ";
    }

    private static int count(String text, String symbol) {
        var count = 0;
        for (var from = 0; (from = text.indexOf(symbol, from)) >= 0; from += symbol.length()) {
            count++;
        }
        return count;
    }
}
