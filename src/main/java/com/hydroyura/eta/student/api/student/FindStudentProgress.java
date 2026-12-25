package com.hydroyura.eta.student.api.student;

import com.hydroyura.eta.student.api.lesson.LessonId;
import java.util.Optional;

/**
 * Read-модель отчёта о прогрессе ученика за период и детализации завершённого урока.
 */
public interface FindStudentProgress {

    /**
     * Отчёт о прогрессе ученика за период; {@code Optional.empty()} для несуществующего или
     * удалённого ученика.
     */
    Optional<StudentProgressReport> findReport(FindStudentProgressQuery query);

    /**
     * Детализация завершённого урока ученика; {@code Optional.empty()} для активного, чужого или
     * несуществующего урока.
     */
    Optional<LessonProgressDetails> findLesson(StudentId studentId, LessonId lessonId);
}
