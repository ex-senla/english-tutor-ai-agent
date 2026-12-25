package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.student.domain.student.LessonStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface LessonDataRepository extends JpaRepository<LessonJpa, UUID> {

    @Query("""
            SELECT l FROM LessonJpa l
            LEFT JOIN FETCH l.words
            WHERE l.id = :id
            """)
    Optional<LessonJpa> findWithWords(@Param("id") UUID id);

    @Query("""
            SELECT l FROM LessonJpa l
            LEFT JOIN FETCH l.words
            WHERE l.studentId = :studentId AND l.status = :status
            """)
    Optional<LessonJpa> findByStudentIdAndStatusWithWords(
            @Param("studentId") UUID studentId,
            @Param("status") LessonStatus status);

    boolean existsByStudentIdAndStatus(UUID studentId, LessonStatus status);

    @Query("""
            SELECT new com.hydroyura.eta.student.infrastructure.persistence.ActiveLessonProjection(
                l.id, l.studentId, l.startedAt)
            FROM LessonJpa l
            WHERE l.studentId IN :studentIds AND l.status = :status
            ORDER BY l.startedAt ASC
            """)
    List<ActiveLessonProjection> findActiveSummariesByStudentIds(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("status") LessonStatus status);

    @Query("""
            SELECT l FROM LessonJpa l
            LEFT JOIN FETCH l.words
            WHERE l.studentId = :studentId AND l.status = :status
              AND l.startedAt >= :from AND l.startedAt <= :to
            ORDER BY l.startedAt DESC, l.id DESC
            """)
    List<LessonJpa> findEndedByStudentIdAndPeriod(
            @Param("studentId") UUID studentId,
            @Param("status") LessonStatus status,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT l FROM LessonJpa l
            LEFT JOIN FETCH l.words
            WHERE l.studentId = :studentId AND l.status = :status
              AND l.startedAt <= :to
            ORDER BY l.startedAt DESC, l.id DESC
            """)
    List<LessonJpa> findEndedByStudentIdUpTo(
            @Param("studentId") UUID studentId,
            @Param("status") LessonStatus status,
            @Param("to") Instant to);

    @Query("""
            SELECT l FROM LessonJpa l
            LEFT JOIN FETCH l.words
            WHERE l.id = :lessonId AND l.studentId = :studentId AND l.status = :status
            """)
    Optional<LessonJpa> findEndedByIdAndStudentId(
            @Param("lessonId") UUID lessonId,
            @Param("studentId") UUID studentId,
            @Param("status") LessonStatus status);
}
