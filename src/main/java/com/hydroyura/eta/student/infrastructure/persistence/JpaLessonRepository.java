package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.LessonStatus;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaLessonRepository implements LessonRepository {

    private final LessonDataRepository dataRepository;

    private final LessonJpaMapper mapper = new LessonJpaMapper();

    private final EntityManager entityManager;

    public JpaLessonRepository(LessonDataRepository dataRepository, EntityManager entityManager) {
        this.dataRepository = dataRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Lesson save(Lesson lesson) {
        var id = lesson.getId().value();
        var existing = dataRepository.findWithWordInfoIds(id);
        if (existing.isEmpty()) {
            entityManager.persist(mapper.toEntity(lesson));
        } else {
            mapper.sync(existing.get(), lesson);
        }
        return lesson;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lesson> findById(LessonId id) {
        return dataRepository.findWithWordInfoIds(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lesson> findActiveByStudentId(StudentId studentId) {
        return dataRepository.findByStudentIdAndStatusWithWordInfoIds(studentId.value(), LessonStatus.ACTIVE)
                .map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsActiveByStudentId(StudentId studentId) {
        return dataRepository.existsByStudentIdAndStatus(studentId.value(), LessonStatus.ACTIVE);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActiveLessonSummary> findActiveSummariesByStudentIds(Collection<StudentId> studentIds) {
        if (studentIds.isEmpty()) {
            return List.of();
        }
        var ids = studentIds.stream()
                .map(StudentId::value)
                .toList();
        return dataRepository.findActiveSummariesByStudentIds(ids, LessonStatus.ACTIVE).stream()
                .map(row -> new ActiveLessonSummary(new LessonId(row.lessonId()), new StudentId(row.studentId()),
                        row.startedAt()))
                .toList();
    }
}
