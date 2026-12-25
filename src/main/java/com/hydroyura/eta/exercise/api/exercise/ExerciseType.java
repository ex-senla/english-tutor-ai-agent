package com.hydroyura.eta.exercise.api.exercise;

import java.util.Objects;

/**
 * Тип упражнения. Значения (имена) хранятся в БД и callback-данных — не переименовывать.
 *
 * <p>Представление типа (метка, инструкция для ученика, формат ответа) живёт здесь, чтобы
 * {@code generator} и шаблоны не сравнивали имена типов; поведение типа (правила промпта, разбор и
 * проверка пунктов) — в {@code exercise.application.type}.</p>
 */
public enum ExerciseType {

    FILL_IN_THE_BLANK("Fill in the blank", "Complete each sentence with the missing word or phrase.",
            AnswerFormat.WRITE_IN),
    MULTIPLE_CHOICE("Multiple choice", "Read each sentence and select the correct option.",
            AnswerFormat.SELECT_OPTION);

    private final String label;

    private final String studentDirections;

    private final AnswerFormat answerFormat;

    ExerciseType(String label, String studentDirections, AnswerFormat answerFormat) {
        this.label = Objects.requireNonNull(label, "label must not be null");
        this.studentDirections = Objects.requireNonNull(studentDirections, "studentDirections must not be null");
        this.answerFormat = Objects.requireNonNull(answerFormat, "answerFormat must not be null");
    }

    /** Название типа для бейджа в PDF и на интерактивной странице. */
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

    /** Тип упражнения режима «Повторение» (issue #102): {@link #FILL_IN_THE_BLANK}. */
    public static ExerciseType reviewMode() {
        return FILL_IN_THE_BLANK;
    }
}
