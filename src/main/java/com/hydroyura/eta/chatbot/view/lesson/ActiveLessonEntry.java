package com.hydroyura.eta.chatbot.view.lesson;

/**
 * Строка блока активных уроков для view-слоя (не зависит от application-слоя).
 */
public record ActiveLessonEntry(String lessonId, String studentName) {
}
