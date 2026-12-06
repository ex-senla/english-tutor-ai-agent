package com.hydroyura.eta.student.api.lesson;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: урок с указанным идентификатором не найден. Находится в
 * {@code student.api.lesson}, чтобы быть доступным другим модулям через named interface
 * {@code lesson} без нарушения границ Modulith.
 */
public class LessonNotFoundException extends DomainException {

    public LessonNotFoundException(LessonId lessonId) {
        super("Lesson not found: " + lessonId);
    }
}
