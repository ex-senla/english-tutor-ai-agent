package com.hydroyura.eta.exercise.api.exercise;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Objects;
import java.util.Set;

/**
 * Команда генерации упражнения.
 *
 * @param teacherId     преподаватель, запрашивающий генерацию; по нему операция сама определяет
 *                      тарифный план и проверяет доступ к теме (флагам тарифа от вызывающего не доверяет).
 * @param topic         тема упражнения — предустановленная тема каталога (по slug) или «своя тема» (текст).
 * @param thematicTopic опциональная тематическая тема (предметно-контекстный слой, например «Travel»);
 *                      {@code null}/blank означает «не задана».
 * @param cefrLevel     код уровня CEFR (A1–C2); валидность значения гарантируется источником
 *                      (enum {@code CefrLevel} ученика в модуле student), поэтому здесь проверяется только непустота.
 * @param wordIds       идентификаторы слов словаря, выбранных для упражнения; может быть пустым.
 * @param remark        опциональное замечание учителя для регенерации; {@code null}/blank —
 *                      замечание отсутствует.
 * @param itemCount     опциональное переопределение числа пунктов (режим «Повторение»: {@code
 *                      2 × dueCount}, issue #102, design D15); {@code null} — по умолчанию
 *                      ({@code eta.exercise.generation.sentence-count}); компактный конструктор
 *                      отвергает значения меньше 1.
 */
public record GenerateExerciseCommand(
        TeacherId teacherId,
        ExerciseType type,
        ExerciseTopic topic,
        String thematicTopic,
        DictionaryId dictionaryId,
        String cefrLevel,
        Set<WordInfoId> wordIds,
        String remark,
        Integer itemCount
) {

    public GenerateExerciseCommand {
        Objects.requireNonNull(teacherId, "teacherId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(cefrLevel, "cefrLevel must not be null");
        if (cefrLevel.isBlank()) {
            throw new IllegalArgumentException("cefrLevel must not be blank");
        }
        Objects.requireNonNull(wordIds, "wordIds must not be null");
        wordIds = Set.copyOf(wordIds);
        if (itemCount != null && itemCount < 1) {
            throw new IllegalArgumentException("itemCount must be at least 1, was " + itemCount);
        }
    }

    public GenerateExerciseCommand(TeacherId teacherId, ExerciseType type, ExerciseTopic topic,
            String thematicTopic, DictionaryId dictionaryId, String cefrLevel, Set<WordInfoId> wordIds) {
        this(teacherId, type, topic, thematicTopic, dictionaryId, cefrLevel, wordIds, null, null);
    }

    public GenerateExerciseCommand(TeacherId teacherId, ExerciseType type, ExerciseTopic topic,
            String thematicTopic, DictionaryId dictionaryId, String cefrLevel, Set<WordInfoId> wordIds,
            String remark) {
        this(teacherId, type, topic, thematicTopic, dictionaryId, cefrLevel, wordIds, remark, null);
    }
}
