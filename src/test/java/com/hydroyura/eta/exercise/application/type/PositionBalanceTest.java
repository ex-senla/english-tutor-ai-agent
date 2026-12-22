package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * T-P4-09 / D24 / F8: детерминированное выравнивание позиций Multiple Choice — правильный вариант
 * ставится на целевую позицию из циклической последовательности {@code 0..3}, перемешанной фиксированным
 * seed'ом; при «константной» позиции LLM ни одна позиция не занята более чем у {@code ceil(n/4)} пунктов.
 */
class PositionBalanceTest {

    private static final long SEED = 42L;

    private final MultipleChoiceContract contract = new MultipleChoiceContract(SEED);

    /** Пять пунктов, где LLM всегда ставит верный вариант на позицию 0 (типичный «смещённый» вывод). */
    private static List<CandidateItem> constantPositionItems() {
        var items = new ArrayList<CandidateItem>();
        var answers = List.of("goes", "plays", "studies", "has", "opens");
        var distractors = List.of(List.of("go", "going", "gone"), List.of("play", "playing", "played"),
                List.of("study", "studying", "studied"), List.of("have", "having", "haves"),
                List.of("open", "opening", "opened"));
        for (var i = 0; i < answers.size(); i++) {
            var options = new ArrayList<String>();
            options.add(answers.get(i)); // верный всегда на позиции 0
            options.addAll(distractors.get(i));
            items.add(new CandidateItem("Sentence number " + (i + 1) + " ___ this form.", options, answers.get(i)));
        }
        return items;
    }

    @Test
    void normalizeShouldBeReproducibleForFixedSeed() {
        var items = constantPositionItems();

        assertThat(contract.normalize(items)).isEqualTo(new MultipleChoiceContract(SEED).normalize(items));
    }

    @Test
    void normalizeShouldBalancePositionsAtFiveItems() {
        var normalized = contract.normalize(constantPositionItems());
        var positions = normalized.stream().map(item -> item.options().indexOf(item.answer())).toList();

        // n = 5: ни одна позиция не занята более чем у ceil(5/4)=2 пунктов
        for (var position = 0; position < 4; position++) {
            final var target = position;
            var count = positions.stream().filter(pos -> pos == target).count();
            assertThat(count).as("position %d", position).isLessThanOrEqualTo(2);
        }
    }

    @Test
    void normalizeShouldKeepAnswerTextExactlyOnceInOptions() {
        var normalized = contract.normalize(constantPositionItems());

        for (var item : normalized) {
            assertThat(item.options()).hasSize(4).contains(item.answer());
            assertThat(item.options().stream().filter(option -> option.equals(item.answer())).count()).isEqualTo(1);
        }
    }

    @Test
    void normalizeShouldPreserveOptionSetPerItem() {
        var originals = constantPositionItems();
        var normalized = contract.normalize(originals);

        for (var i = 0; i < originals.size(); i++) {
            assertThat(normalized.get(i).options())
                    .containsExactlyInAnyOrderElementsOf(originals.get(i).options());
        }
    }
}
