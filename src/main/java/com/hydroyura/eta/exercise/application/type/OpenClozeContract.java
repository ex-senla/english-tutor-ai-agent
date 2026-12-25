package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Open Cloze: ученик сам вписывает пропущенное слово/форму без подсказки-леммы (issue #103, design D5).
 * Схема ответа LLM: {@code {"items":[{"sentence","answer"}]}}; ровно один пропуск {@code ___}, скобки
 * запрещены полностью, ответ — единственный канонический из не более чем трёх слов.
 */
public class OpenClozeContract implements ExerciseTypeContract {

    static final int MAX_ANSWER_WORDS = 3;

    @Override
    public ExerciseType type() {
        return ExerciseType.OPEN_CLOZE;
    }

    @Override
    public Optional<String> promptResource() {
        return Optional.of("/exercise/prompts/types/open-cloze.txt");
    }

    @Override
    public List<CandidateItem> parse(String completionText) {
        return CandidateItemParser.parse(completionText);
    }

    @Override
    public List<Violation> validateItem(CandidateItem item, int itemIndex) {
        var violations = new ArrayList<Violation>();
        var label = ContractItemChecks.label(itemIndex);
        if (!item.options().isEmpty()) {
            violations.add(Violation.of(ViolationCode.TYPE_MISMATCH, itemIndex,
                    label + "open cloze items must not have options"));
        }
        violations.addAll(ContractItemChecks.checkBlank(item, itemIndex));
        if (item.sentence().contains("(") || item.sentence().contains(")")) {
            violations.add(Violation.of(ViolationCode.HINT_FORBIDDEN, itemIndex,
                    label + "open cloze items must not contain a hint or parentheses"));
        }
        violations.addAll(ContractItemChecks.answerShape(item.answer(), MAX_ANSWER_WORDS, itemIndex));
        return violations;
    }

    @Override
    public List<Violation> validateSet(List<CandidateItem> items) {
        return List.of();
    }
}
