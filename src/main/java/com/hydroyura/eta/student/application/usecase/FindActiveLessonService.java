package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FindActiveLessonService implements FindActiveLesson {

    private final LessonRepository lessonRepository;

    @Override
    public Optional<LessonId> findByStudentId(StudentId studentId) {
        return lessonRepository.findActiveByStudentId(studentId)
                .map(l -> l.getId());
    }

    @Override
    public boolean existsByStudentId(StudentId studentId) {
        return lessonRepository.existsActiveByStudentId(studentId);
    }

    @Override
    public List<ActiveLessonSummary> findActiveByStudentIds(Set<StudentId> studentIds) {
        Objects.requireNonNull(studentIds, "studentIds must not be null");
        if (studentIds.isEmpty()) {
            return List.of();
        }
        return lessonRepository.findActiveSummariesByStudentIds(studentIds);
    }
}
