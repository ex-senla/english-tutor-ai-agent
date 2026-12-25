package com.hydroyura.eta.exercise.api.exercise;

/**
 * Тема упражнения: предустановленная тема каталога (по стабильному slug), «своя тема»
 * (канонический свободный текст после LLM-валидации) или тема режима «Повторение»
 * (issue #102, design D6).
 */
public sealed interface ExerciseTopic permits CatalogTopic, CustomTopic, ReviewTopic {
}
