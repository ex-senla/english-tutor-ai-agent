package com.hydroyura.eta.teacher.api.teacher;

/**
 * Лёгкая read-проекция привязанного к учителю Telegram-чата и его роли (#148): используется
 * chatbot-ом для сверки chat-scoped списка команд нативного меню при старте.
 */
public record TeacherTelegramChat(TeacherId teacherId, long chatId, boolean admin) {
}
