package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.List;
import java.util.Objects;

/**
 * Контракт типа упражнения: что именно LLM должна вернуть и как это разобрать, проверить и показать.
 * Один контракт на каждое значение {@link ExerciseType} (проверяет {@link ExerciseTypeContracts}).
 *
 * <p>Правила формата ответа описаны <b>только</b> в ресурсе {@link #promptResource()}; схема разбора
 * здесь обязана с ним совпадать (тест разбирает JSON-пример из ресурса своим контрактом).</p>
 */
public interface ExerciseTypeContract {

    ExerciseType type();

    /** Classpath-путь файла правил типа (слой 2 промпта), например {@code /exercise/prompts/types/gap-fill.txt}. */
    String promptResource();

    /**
     * Разбирает текст ответа LLM: снимает markdown-ограждения и обрамляющий текст (берётся JSON-объект от
     * первой {@code {} до последней {@code }}), BOM, разбирает {@code items}.
     *
     * @throws LlmResponseFormatException ответ не разбирается по схеме
     */
    List<CandidateItem> parse(String completionText);

    /**
     * Минимальная структурная проверка (перенос прежней проверки адаптера): непустые поля и форма
     * вариантов своего типа. Возвращает описания проблем (пусто — структура корректна). Полный конвейер
     * проверок (число пунктов, дубликаты, тема, CEFR) — отдельный валидатор.
     */
    List<String> checkStructure(List<CandidateItem> items);

    /** Текстовая сводка упражнения {@code N. sentence} + {@code A) … D)} для {@code Exercise.content}. */
    default String renderContent(List<CandidateItem> items) {
        Objects.requireNonNull(items, "items must not be null");
        var content = new StringBuilder();
        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            if (i > 0) {
                content.append('\n');
            }
            content.append(i + 1).append(". ").append(item.sentence());
            for (var j = 0; j < item.options().size(); j++) {
                content.append('\n').append((char) ('A' + j)).append(") ").append(item.options().get(j));
            }
        }
        return content.toString();
    }
}
