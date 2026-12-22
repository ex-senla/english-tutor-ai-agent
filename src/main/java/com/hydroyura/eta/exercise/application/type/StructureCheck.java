package com.hydroyura.eta.exercise.application.type;

import java.util.ArrayList;
import java.util.List;

/**
 * Минимальная структурная проверка пунктов, общая для всех типов: ответ содержит пункты, у каждого
 * непустые предложение и правильный ответ. Это перенос прежней проверки адаптера генерации (поведение
 * не слабее); форма вариантов — в контрактах типов.
 */
final class StructureCheck {

    private StructureCheck() {
    }

    static List<String> common(List<CandidateItem> items) {
        var problems = new ArrayList<String>();
        if (items.isEmpty()) {
            problems.add("the response contains no items");
            return problems;
        }
        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            if (item.sentence().isBlank()) {
                problems.add(itemLabel(i) + "sentence is blank");
            }
            if (item.answer().isBlank()) {
                problems.add(itemLabel(i) + "answer is blank");
            }
        }
        return problems;
    }

    static String itemLabel(int index) {
        return "item " + (index + 1) + ": ";
    }
}
