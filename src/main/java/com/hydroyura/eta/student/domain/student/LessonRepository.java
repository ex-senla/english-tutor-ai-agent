package com.hydroyura.eta.student.domain.student;

import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LessonRepository {

    Lesson save(Lesson lesson);

    Optional<Lesson> findById(LessonId id);

    Optional<Lesson> findActiveByStudentId(StudentId studentId);

    boolean existsActiveByStudentId(StudentId studentId);

    /**
     * Активные уроки набора учеников (проекция без слов урока), порядок — {@code startedAt ASC}.
     */
    List<ActiveLessonSummary> findActiveSummariesByStudentIds(Collection<StudentId> studentIds);

    /**
     * Завершённые уроки ученика за период по дате начала: {@code startedAt DESC, id DESC}; слова
     * урока в порядке {@code position ASC}. Пустая нижняя граница — без ограничения снизу.
     */
    List<Lesson> findEndedByStudentId(StudentId studentId, Optional<Instant> from, Instant to);

    /**
     * Завершённый урок ученика по идентификатору со словами в порядке {@code position ASC}.
     */
    Optional<Lesson> findEndedByIdAndStudentId(LessonId lessonId, StudentId studentId);
}
