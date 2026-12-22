package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;

/**
 * Multiple Choice: ученик выбирает один из четырёх вариантов (распознавание и различение). Схема
 * ответа LLM: {@code {"items":[{"sentence","options":[4],"answer"}]}}; ответ — точный текст одного из
 * вариантов.
 */
public class MultipleChoiceContract implements ExerciseTypeContract {

    static final int OPTION_COUNT = 4;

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
    public List<String> checkStructure(List<CandidateItem> items) {
        var problems = StructureCheck.common(items);
        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            var label = StructureCheck.itemLabel(i);
            if (item.options().size() != OPTION_COUNT) {
                problems.add(label + "expected exactly " + OPTION_COUNT + " options but found "
                        + item.options().size());
                continue;
            }
            if (item.options().stream().anyMatch(String::isBlank)) {
                problems.add(label + "options must not be blank");
            }
            if (!item.answer().isBlank() && !item.options().contains(item.answer())) {
                problems.add(label + "answer must be exactly one of the options");
            }
        }
        return problems;
    }
}
