package com.hydroyura.eta.exercise.api.exercise;

import java.util.List;
import java.util.Objects;

/**
 * Тип упражнения. Значения (имена) хранятся в БД и callback-данных — не переименовывать.
 *
 * <p>Представление типа (метка, инструкция для ученика, формат ответа, признак «генерируется LLM»)
 * живёт здесь, чтобы {@code generator} и шаблоны не сравнивали имена типов; поведение типа (правила
 * промпта, разбор и проверка пунктов) — в {@code exercise.application.type}.</p>
 */
public enum ExerciseType {

    FILL_IN_THE_BLANK("Fill in the blank", "Complete each sentence with the missing word or phrase.",
            AnswerFormat.WRITE_IN, true),
    MULTIPLE_CHOICE("Multiple choice", "Read each sentence and select the correct option.",
            AnswerFormat.SELECT_OPTION, true),
    MATCHING("Matching", "Match each word with its translation.",
            AnswerFormat.SELECT_OPTION, false),
    SENTENCE_TRANSFORMATION("Sentence transformation",
            "Rewrite each sentence so that it means the same, using the task in the item.",
            AnswerFormat.WRITE_IN, true),
    OPEN_CLOZE("Open cloze", "Complete each sentence with the missing word or phrase. There is no hint.",
            AnswerFormat.WRITE_IN, true);

    private static final List<ExerciseType> GENERATION_TYPES = List.of(FILL_IN_THE_BLANK, MULTIPLE_CHOICE, MATCHING);

    private final String label;

    private final String studentDirections;

    private final AnswerFormat answerFormat;

    private final boolean usesLlm;

    ExerciseType(String label, String studentDirections, AnswerFormat answerFormat, boolean usesLlm) {
        this.label = Objects.requireNonNull(label, "label must not be null");
        this.studentDirections = Objects.requireNonNull(studentDirections, "studentDirections must not be null");
        this.answerFormat = Objects.requireNonNull(answerFormat, "answerFormat must not be null");
        this.usesLlm = usesLlm;
    }

    /** Название типа для бейджа в PDF, на интерактивной странице и в ревью. */
    public String label() {
        return label;
    }

    /** Инструкция ученику (английский текст, показывается над пунктами). */
    public String studentDirections() {
        return studentDirections;
    }

    public AnswerFormat answerFormat() {
        return answerFormat;
    }

    /**
     * Генерируется ли тип через LLM. {@code false} — детерминированная сборка из данных словаря
     * (без грамматической темы, без LLM-метрик и без квоты {@code GENERATE}).
     */
    public boolean usesLlm() {
        return usesLlm;
    }

    public static List<ExerciseType> generationTypes() {
        return GENERATION_TYPES;
    }

    public boolean isGenerationAllowed() {
        return GENERATION_TYPES.contains(this);
    }

    /** Тип упражнения режима «Повторение» (issue #102): {@link #FILL_IN_THE_BLANK}. */
    public static ExerciseType reviewMode() {
        return FILL_IN_THE_BLANK;
    }
}
