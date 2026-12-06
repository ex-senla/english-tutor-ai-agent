package com.hydroyura.eta.teacher.api.teacher;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Узкое доменное исключение: преподаватель с таким идентификатором (например, Telegram
 * chatId) уже зарегистрирован. Находится в {@code teacher.api.teacher}, чтобы быть доступным
 * модулю chatbot без нарушения границ Modulith.
 */
public class TeacherAlreadyExistsException extends DomainException {

    public TeacherAlreadyExistsException(Object identifier) {
        super("Teacher with identifier '" + identifier + "' already exists");
    }
}
