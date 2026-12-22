package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;

/**
 * Gap Fill: ученик пишет пропущенную форму (активное воспроизведение). Схема ответа LLM:
 * {@code {"items":[{"sentence","answer"}]}}, вариантов нет.
 */
public class GapFillContract implements ExerciseTypeContract {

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
    public List<String> checkStructure(List<CandidateItem> items) {
        var problems = StructureCheck.common(items);
        for (var i = 0; i < items.size(); i++) {
            if (!items.get(i).options().isEmpty()) {
                problems.add(StructureCheck.itemLabel(i) + "gap fill items must not have options");
            }
        }
        return problems;
    }
}
