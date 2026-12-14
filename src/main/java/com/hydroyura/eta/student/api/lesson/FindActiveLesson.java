package com.hydroyura.eta.student.api.lesson;

import com.hydroyura.eta.student.api.student.StudentId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface FindActiveLesson {

    Optional<LessonId> findByStudentId(StudentId studentId);

    boolean existsByStudentId(StudentId studentId);

    /**
     * Возвращает активные уроки учеников набора, упорядоченные по {@code startedAt ASC}.
     * Пустой набор — пустой список без обращения к БД.
     */
    List<ActiveLessonSummary> findActiveByStudentIds(Set<StudentId> studentIds);
}
