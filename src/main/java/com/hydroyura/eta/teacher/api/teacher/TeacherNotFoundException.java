package com.hydroyura.eta.teacher.api.teacher;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: преподаватель с указанным идентификатором не найден. Находится в
 * {@code teacher.api.teacher}, чтобы быть доступным другим модулям через named interface
 * {@code teacher} без нарушения границ Modulith.
 */
public class TeacherNotFoundException extends DomainException {

    public TeacherNotFoundException(TeacherId teacherId) {
        super("Teacher not found: " + teacherId);
    }
}
