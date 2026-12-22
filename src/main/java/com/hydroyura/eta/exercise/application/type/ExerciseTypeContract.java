package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.Violation;
import java.util.List;
import java.util.Objects;

/**
 * Контракт типа упражнения: что именно LLM должна вернуть и как это разобрать, проверить и показать.
 * Один контракт на каждое значение {@link ExerciseType} (проверяет {@link ExerciseTypeContracts}).
 *
 * <p>Правила формата ответа описаны <b>только</b> в ресурсе {@link #promptResource()}; схема разбора
 * здесь обязана с ним совпадать (тест разбирает JSON-пример из ресурса своим контрактом).</p>
 *
 * <p>Общие проверки (число пунктов, обязательные поля, дубликаты, длина по CEFR, тема) — в
 * {@code ExerciseValidator}; здесь — правила, специфичные для типа (D20).</p>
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
     * Правила типа для одного пункта (соответствие типу, корректный ответ, подсказка-лемма, варианты).
     * Обязательные поля (пустые sentence/answer), пропуск {@code ___}, длина предложения и тема проверяются
     * общим конвейером.
     *
     * @param itemIndex 0-based индекс пункта для нумерации в сообщениях
     */
    List<Violation> validateItem(CandidateItem item, int itemIndex);

    /** Правила типа на уровне набора (например, эквивалентность вариантов MC по стяжению). */
    List<Violation> validateSet(List<CandidateItem> items);

    /**
     * Детерминированная нормализация набора после успешной валидации. По умолчанию — без изменений;
     * Multiple Choice переопределяет для выравнивания позиций правильного варианта (D24).
     */
    default List<CandidateItem> normalize(List<CandidateItem> items) {
        return items;
    }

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
