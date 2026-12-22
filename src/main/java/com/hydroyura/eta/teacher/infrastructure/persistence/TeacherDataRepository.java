package com.hydroyura.eta.teacher.infrastructure.persistence;

import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TeacherDataRepository extends JpaRepository<TeacherJpa, UUID> {

    @Query("""
            SELECT t FROM TeacherJpa t
            LEFT JOIN FETCH t.identifiers
            LEFT JOIN FETCH t.studentIds
            WHERE t.id = :id
            """)
    Optional<TeacherJpa> findWithChildren(@Param("id") UUID id);

    @Query("""
            SELECT DISTINCT t FROM TeacherJpa t
            JOIN FETCH t.identifiers i
            LEFT JOIN FETCH t.studentIds
            WHERE i.id.identifierType = :type AND i.identifierValue = :value
            """)
    Optional<TeacherJpa> findByIdentifier(
            @Param("type") IdentifierType type,
            @Param("value") String value);

    @Query("""
            SELECT new com.hydroyura.eta.teacher.infrastructure.persistence.TeacherRow(
                t.id, t.name, t.admin)
            FROM TeacherJpa t
            ORDER BY t.name
            """)
    List<TeacherRow> findAllInfos();

    @Query("""
            SELECT new com.hydroyura.eta.teacher.infrastructure.persistence.TeacherRow(
                t.id, t.name, t.admin)
            FROM TeacherJpa t
            WHERE t.id = :id
            """)
    Optional<TeacherRow> findInfoById(@Param("id") UUID id);

    @Query("""
            SELECT new com.hydroyura.eta.teacher.infrastructure.persistence.TeacherRow(
                t.id, t.name, t.admin)
            FROM TeacherJpa t
            WHERE t.id IN :ids
            """)
    List<TeacherRow> findInfosByIds(@Param("ids") Collection<UUID> ids);

    @Query("""
            SELECT new com.hydroyura.eta.teacher.infrastructure.persistence.TeacherPlanRow(
                t.id, t.admin, t.subscriptionPlan)
            FROM TeacherJpa t
            WHERE t.id = :id
            """)
    Optional<TeacherPlanRow> findPlanById(@Param("id") UUID id);

    @Query("""
            SELECT i.id.teacherId FROM TeacherIdentifierJpa i
            WHERE i.id.identifierType = :type AND i.identifierValue = :value
            """)
    Optional<UUID> findIdByIdentifier(
            @Param("type") IdentifierType type,
            @Param("value") String value);

    @Query("""
            SELECT i.identifierValue FROM TeacherIdentifierJpa i
            WHERE i.id.teacherId = :teacherId AND i.id.identifierType = :type
            """)
    Optional<String> findIdentifierValue(
            @Param("teacherId") UUID teacherId,
            @Param("type") IdentifierType type);

    @Query("""
            SELECT new com.hydroyura.eta.teacher.infrastructure.persistence.TeacherChatRow(
                t.id, i.identifierValue, t.admin)
            FROM TeacherJpa t
            JOIN t.identifiers i
            WHERE i.id.identifierType = :type
            ORDER BY t.id
            """)
    List<TeacherChatRow> findAllTelegramChats(@Param("type") IdentifierType type);

    @Query(value = """
            SELECT ts.student_id FROM teacher_student ts WHERE ts.teacher_id = :teacherId
            """, nativeQuery = true)
    Set<UUID> findStudentIds(@Param("teacherId") UUID teacherId);
}
