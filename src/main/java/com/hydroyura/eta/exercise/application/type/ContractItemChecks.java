package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.List;

/**
 * Общие проверки пункта для контрактов типов (#166 PR-5, F-3): единственная реализация
 * {@code checkBlank}, общая для {@link GapFillContract} и {@link MultipleChoiceContract}
 * (раньше дублировалась в обоих контрактах).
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
                "item " + (itemIndex + 1) + ": the sentence must contain exactly one \"___\" but found " + count));
    }

    private static int count(String text, String symbol) {
        var count = 0;
        for (var from = 0; (from = text.indexOf(symbol, from)) >= 0; from += symbol.length()) {
            count++;
        }
        return count;
    }
}
