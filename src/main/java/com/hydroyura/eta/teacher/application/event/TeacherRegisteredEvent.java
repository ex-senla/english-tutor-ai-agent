package com.hydroyura.eta.teacher.application.event;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;

/**
 * Событие успешной регистрации преподавателя. Публикуется внутри транзакции регистрации и
 * доставляется слушателям только после её фиксации.
 */
public record TeacherRegisteredEvent(TeacherId teacherId) {
}
