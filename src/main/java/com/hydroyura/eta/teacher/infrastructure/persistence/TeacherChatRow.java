package com.hydroyura.eta.teacher.infrastructure.persistence;

import java.util.UUID;

/**
 * Конструкторная JPQL-проекция строки {@code teacher_identifier} с TELEGRAM-идентификатором
 * (issue #148): id учителя, сырое значение идентификатора (парсится построчно) и флаг admin.
 */
public record TeacherChatRow(UUID teacherId, String chatId, boolean admin) {
}
