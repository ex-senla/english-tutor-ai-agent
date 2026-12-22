package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Multiple Choice: ученик выбирает один из четырёх вариантов (распознавание и различение). Схема
 * ответа LLM: {@code {"items":[{"sentence","options":[4],"answer"}]}}; ответ — точный текст одного из
 * вариантов.
 *
 * <p>Позиция правильного варианта задаётся кодом (D24): {@link #normalize(List)} после успешной
 * валидации переставляет варианты детерминированно — циклические целевые позиции {@code 0..3},
 * перемешанные seed'ом от стабильного хэша набора (инъектируемым для тестов). Позиция LLM не
 * отбраковывается.</p>
 */
public class MultipleChoiceContract implements ExerciseTypeContract {

    static final int OPTION_COUNT = 4;

    private final Long fixedSeed;

    public MultipleChoiceContract() {
        this.fixedSeed = null;
    }

    /** Конструктор с фиксированным seed для детерминированных тестов позиционирования. */
    public MultipleChoiceContract(long fixedSeed) {
        this.fixedSeed = fixedSeed;
    }

    @Override
    public ExerciseType type() {
        return ExerciseType.MULTIPLE_CHOICE;
    }

    @Override
    public String promptResource() {
        return "/exercise/prompts/types/multiple-choice.txt";
    }

    @Override
    public List<CandidateItem> parse(String completionText) {
        return CandidateItemParser.parse(completionText);
    }

    @Override
    public List<Violation> validateItem(CandidateItem item, int itemIndex) {
        var violations = new ArrayList<Violation>();
        var label = label(itemIndex);

        violations.addAll(checkBlank(item, itemIndex));

        if (item.options().isEmpty()) {
            violations.add(Violation.of(ViolationCode.MISSING_FIELD, itemIndex, label + "options are missing"));
        } else if (item.options().size() != OPTION_COUNT) {
            violations.add(Violation.of(ViolationCode.TYPE_MISMATCH, itemIndex,
                    label + "expected exactly " + OPTION_COUNT + " options but found " + item.options().size()));
        } else {
            for (var option : item.options()) {
                if (option.isBlank()) {
                    violations.add(Violation.of(ViolationCode.MISSING_FIELD, itemIndex, label
                            + "options must not be blank"));
                    break;
                }
            }
        }

        if (item.sentence().contains("(") || item.sentence().contains(")")) {
            violations.add(Violation.of(ViolationCode.HINT_FORBIDDEN, itemIndex,
                    label + "multiple choice items must not contain a lemma hint"));
        }

        if (!item.answer().isBlank() && item.options().size() == OPTION_COUNT) {
            var matches = item.options().stream().filter(option -> option.equals(item.answer())).count();
            if (matches != 1) {
                violations.add(Violation.of(ViolationCode.ANSWER_NOT_IN_OPTIONS, itemIndex,
                        label + "answer must be exactly one of the options"));
            }
        }
        return violations;
    }

    private static List<Violation> checkBlank(CandidateItem item, int itemIndex) {
        var count = count(item.sentence(), "___");
        if (count == 1) {
            return List.of();
        }
        return List.of(Violation.of(ViolationCode.BLANK_COUNT, itemIndex,
                label(itemIndex) + "the sentence must contain exactly one \"___\" but found " + count));
    }

    @Override
    public List<Violation> validateSet(List<CandidateItem> items) {
        var violations = new ArrayList<Violation>();
        for (var i = 0; i < items.size(); i++) {
            var options = items.get(i).options();
            for (var a = 0; a < options.size(); a++) {
                for (var b = a + 1; b < options.size(); b++) {
                    if (AnswerNormalizer.equivalent(options.get(a), options.get(b))) {
                        violations.add(Violation.of(ViolationCode.AMBIGUOUS_OPTIONS, i,
                                label(i) + "options \"" + options.get(a) + "\" and \"" + options.get(b)
                                        + "\" are equivalent"));
                    }
                }
            }
        }
        return violations;
    }

    @Override
    public List<CandidateItem> normalize(List<CandidateItem> items) {
        var seed = fixedSeed != null ? fixedSeed : seedOf(items);
        var positions = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(positions, new SplittableRandom(seed));

        var result = new ArrayList<CandidateItem>(items.size());
        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            if (item.options().size() != OPTION_COUNT) {
                result.add(item);
                continue;
            }
            result.add(moveAnswerTo(item, positions.get(i % OPTION_COUNT)));
        }
        return result;
    }

    private static CandidateItem moveAnswerTo(CandidateItem item, int target) {
        var options = new ArrayList<>(item.options());
        var correctIndex = options.indexOf(item.answer());
        if (correctIndex < 0) {
            return item;
        }
        options.remove(correctIndex);
        options.add(target, item.answer());
        return new CandidateItem(item.sentence(), options, item.answer());
    }

    /** Стабильный хэш набора (не {@code Object.hashCode}): одинаков для одного и того же набора. */
    private static long seedOf(List<CandidateItem> items) {
        long seed = 17;
        for (var item : items) {
            seed = 31 * seed + item.sentence().hashCode();
            seed = 31 * seed + item.answer().hashCode();
            for (var option : item.options()) {
                seed = 31 * seed + option.hashCode();
            }
        }
        return seed;
    }

    private static String label(int itemIndex) {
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
