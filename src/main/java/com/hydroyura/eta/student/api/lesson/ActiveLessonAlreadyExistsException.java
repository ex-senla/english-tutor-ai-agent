package com.hydroyura.eta.student.api.lesson;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное нарушение инварианта «один активный урок на ученика»: попытка начать
 * новый урок, когда у ученика уже есть урок со статусом {@code ACTIVE}.
 *
 * <p>Размещён в {@code student.api.lesson}, чтобы модуль chatbot мог точечно
 * отреагировать в UI без нарушения границ Modulith (named interface {@code lesson}).</p>
 */
public class ActiveLessonAlreadyExistsException extends DomainException {

    public ActiveLessonAlreadyExistsException(String studentId) {
        super("Student already has an active lesson: " + studentId);
    }
}
