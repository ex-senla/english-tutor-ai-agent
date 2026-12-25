package com.hydroyura.eta.exercise.api.exercise;

/**
 * Публичный read-порт витрины качества упражнений для админ-панели (две SQL-проекции, без N+1).
 */
public interface ExerciseFeedbackQuery {

    ExerciseFeedbackOverview overview();
}
