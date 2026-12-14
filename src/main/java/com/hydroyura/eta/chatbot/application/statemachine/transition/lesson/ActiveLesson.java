package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import java.util.Objects;

/**
 * Активный урок действующего учителя с именем ученика — единая цель возобновления и завершения.
 */
public record ActiveLesson(LessonId lessonId, StudentId studentId, String studentName) {

    public ActiveLesson {
        Objects.requireNonNull(lessonId, "lessonId must not be null");
        Objects.requireNonNull(studentId, "studentId must not be null");
        Objects.requireNonNull(studentName, "studentName must not be null");
    }
}
