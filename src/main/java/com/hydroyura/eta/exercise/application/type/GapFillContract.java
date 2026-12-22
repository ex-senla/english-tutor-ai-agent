package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Gap Fill: ученик пишет пропущенную форму (активное воспроизведение). Схема ответа LLM:
 * {@code {"items":[{"sentence","answer"}]}}, вариантов нет. Один пропуск {@code ___}, один
 * канонический ответ; знаменательный ответ требует подсказки-леммы {@code ___ (go)}.
 */
public class GapFillContract implements ExerciseTypeContract {

    /** Подсказка-лемма сразу после пропуска: {@code ___ (go)}. */
    private static final Pattern HINT = Pattern.compile("___\\s*\\([^)]*\\)");

    @Override
    public ExerciseType type() {
        return ExerciseType.FILL_IN_THE_BLANK;
    }

    @Override
    public String promptResource() {
        return "/exercise/prompts/types/gap-fill.txt";
    }

    @Override
    public List<CandidateItem> parse(String completionText) {
        return CandidateItemParser.parse(completionText);
    }

    @Override
    public List<Violation> validateItem(CandidateItem item, int itemIndex) {
        var violations = new ArrayList<Violation>();
        if (!item.options().isEmpty()) {
            violations.add(Violation.of(ViolationCode.TYPE_MISMATCH, itemIndex,
                    label(itemIndex) + "gap fill items must not have options"));
        }
        violations.addAll(checkBlank(item, itemIndex));
        violations.addAll(checkHint(item, itemIndex));
        violations.addAll(checkAnswer(item, itemIndex));
        return violations;
    }

    @Override
    public List<Violation> validateSet(List<CandidateItem> items) {
        return List.of();
    }

    private static List<Violation> checkBlank(CandidateItem item, int itemIndex) {
        var count = count(item.sentence(), "___");
        if (count == 1) {
            return List.of();
        }
        return List.of(Violation.of(ViolationCode.BLANK_COUNT, itemIndex,
                label(itemIndex) + "the sentence must contain exactly one \"___\" but found " + count));
    }

    private static List<Violation> checkHint(CandidateItem item, int itemIndex) {
        var violations = new ArrayList<Violation>();
        var sentence = item.sentence();
        var open = count(sentence, '(');
        var close = count(sentence, ')');
        var hasHint = HINT.matcher(sentence).find();

        if (open != close) {
            violations.add(Violation.of(ViolationCode.HINT_FORBIDDEN, itemIndex,
                    label(itemIndex) + "unbalanced parentheses in the sentence"));
        } else if (open > 0 && (!hasHint || open > 1)) {
            violations.add(Violation.of(ViolationCode.HINT_FORBIDDEN, itemIndex,
                    label(itemIndex) + "parentheses are allowed only as a hint \"___ (lemma)\" after the blank"));
        }

        var contentAnswer = !FunctionWords.isFunctionWordAnswer(item.answer());
        if (contentAnswer && !hasHint) {
            violations.add(Violation.of(ViolationCode.HINT_MISSING, itemIndex,
                    label(itemIndex) + "a content-word answer requires a hint \"___ (lemma)\" after the blank"));
        }
        return violations;
    }

    private static List<Violation> checkAnswer(CandidateItem item, int itemIndex) {
        var answer = item.answer();
        var violations = new ArrayList<Violation>();
        if (answer.isBlank()) {
            return violations; // MISSING_FIELD — общая проверка
        }
        if (AnswerNormalizer.wordCount(answer) > 4) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label(itemIndex) + "the answer must be at most 4 words"));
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

    private static int count(String text, char symbol) {
        var count = 0;
        for (var i = 0; i < text.length(); i++) {
            if (text.charAt(i) == symbol) {
                count++;
            }
        }
        return count;
    }

    private static int count(String text, String symbol) {
        var count = 0;
        for (var from = 0; (from = text.indexOf(symbol, from)) >= 0; from += symbol.length()) {
            count++;
        }
        return count;
    }

    private static String label(int itemIndex) {
        return "item " + (itemIndex + 1) + ": ";
    }
}
