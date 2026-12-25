package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.LessonStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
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
        var existing = dataRepository.findWithWords(id);
        if (existing.isEmpty()) {
            entityManager.persist(mapper.toEntity(lesson));
        } else {
            var entity = existing.get();
            var rootChanged = isRootChanged(entity, lesson);
            mapper.sync(entity, lesson);
            // Слова урока — inverse @OneToMany (mappedBy = "lesson"): мутация дочерней
            // коллекции не пачкает корень LessonJpa, и @Version корня не инкрементировался бы.
            // Если скаляры корня не изменились — принудительно инкрементируем версию, чтобы
            // retry-обёртки AddWordToLesson / EndLesson ловили OptimisticLockingFailureException
            // и на изменении слов (D9, #138). Если корень уже грязный (например, end()),
            // Hibernate инкрементирует версию сам — дополнительный force increment дал бы +2
            // (QA Planner R1/F1).
            if (!rootChanged) {
                entityManager.lock(entity, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
            }
        }
        return lesson;
    }

    private static boolean isRootChanged(LessonJpa entity, Lesson domain) {
        return !Objects.equals(entity.getStudentId(), domain.getStudentId().value())
                || !Objects.equals(entity.getName(), domain.getName())
                || !Objects.equals(entity.getStatus(), domain.getStatus())
                || !Objects.equals(entity.getStartedAt(), domain.getStartedAt())
                || !Objects.equals(entity.getEndedAt(), domain.getEndedAt());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lesson> findById(LessonId id) {
        return dataRepository.findWithWords(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lesson> findActiveByStudentId(StudentId studentId) {
        return dataRepository.findByStudentIdAndStatusWithWords(studentId.value(), LessonStatus.ACTIVE)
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

    @Override
    @Transactional(readOnly = true)
    public List<Lesson> findEndedByStudentId(StudentId studentId, Optional<Instant> from, Instant to) {
        var rows = from
                .map(value -> dataRepository.findEndedByStudentIdAndPeriod(studentId.value(), LessonStatus.ENDED,
                        value, to))
                .orElseGet(() -> dataRepository.findEndedByStudentIdUpTo(studentId.value(), LessonStatus.ENDED, to));
        return rows.stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lesson> findEndedByIdAndStudentId(LessonId lessonId, StudentId studentId) {
        return dataRepository.findEndedByIdAndStudentId(lessonId.value(), studentId.value(), LessonStatus.ENDED)
                .map(mapper::toDomain);
    }
}
