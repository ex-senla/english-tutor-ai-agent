package com.hydroyura.eta.exercise.api.exercise;

/**
 * Тема упражнения: предустановленная тема каталога (по стабильному slug), «своя тема»
 * (канонический свободный текст после LLM-валидации), тема режима «Повторение»
 * (issue #102, design D6) или «без темы» для детерминированного типа (issue #103, design D4).
 */
public sealed interface ExerciseTopic permits CatalogTopic, CustomTopic, ReviewTopic, NoTopic {
}
