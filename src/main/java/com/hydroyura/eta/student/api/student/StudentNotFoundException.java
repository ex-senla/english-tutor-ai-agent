package com.hydroyura.eta.student.api.student;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: ученик с указанным идентификатором не найден (или удалён). Находится в
 * {@code student.api.student}, чтобы быть доступным другим модулям через named interface
 * {@code student} без нарушения границ Modulith.
 */
public class StudentNotFoundException extends DomainException {

    public StudentNotFoundException(StudentId studentId) {
        super("Student not found: " + studentId);
    }
}
