package com.hydroyura.eta.support.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SupportDataRepository extends JpaRepository<SupportThreadJpa, UUID> {

    @Query("""
            SELECT DISTINCT t FROM SupportThreadJpa t
            LEFT JOIN FETCH t.messages
            WHERE t.id = :id
            """)
    Optional<SupportThreadJpa> findWithMessagesById(@Param("id") UUID id);

    @Query("""
            SELECT DISTINCT t FROM SupportThreadJpa t
            LEFT JOIN FETCH t.messages
            WHERE t.teacherId = :teacherId
              AND t.status = com.hydroyura.eta.support.domain.thread.SupportThreadStatus.OPEN
            """)
    List<SupportThreadJpa> findOpenByTeacherIdWithMessages(@Param("teacherId") UUID teacherId);

    @Query("""
            SELECT t FROM SupportThreadJpa t
            LEFT JOIN FETCH t.messages
            ORDER BY COALESCE(t.lastMessageAt, t.createdAt) DESC
            """)
    List<SupportThreadJpa> findAllWithMessages();

    @Query("""
            SELECT new com.hydroyura.eta.support.infrastructure.persistence.SupportThreadRow(
                t.id, t.teacherId, t.createdAt, t.lastMessageAt)
            FROM SupportThreadJpa t
            ORDER BY COALESCE(t.lastMessageAt, t.createdAt) DESC
            """)
    List<SupportThreadRow> findAllSummaries();

    @Query("""
            SELECT new com.hydroyura.eta.support.infrastructure.persistence.SupportThreadRow(
                t.id, t.teacherId, t.createdAt, t.lastMessageAt)
            FROM SupportThreadJpa t
            WHERE t.status = com.hydroyura.eta.support.domain.thread.SupportThreadStatus.OPEN
            ORDER BY COALESCE(t.lastMessageAt, t.createdAt) DESC
            """)
    List<SupportThreadRow> findAllOpenSummaries();

    @Query("""
            SELECT new com.hydroyura.eta.support.infrastructure.persistence.SupportThreadRow(
                t.id, t.teacherId, t.createdAt, t.lastMessageAt)
            FROM SupportThreadJpa t
            WHERE t.id = :id
            """)
    Optional<SupportThreadRow> findSummaryById(@Param("id") UUID id);

    @Query("""
            SELECT new com.hydroyura.eta.support.infrastructure.persistence.SupportMessageRow(
                m.id, m.author, m.text, m.createdAt)
            FROM SupportMessageJpa m
            WHERE m.thread.id = :threadId
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    List<SupportMessageRow> findMessagesByThreadId(@Param("threadId") UUID threadId, Limit limit);

    @Query(value = """
            SELECT COUNT(*)
            FROM (
                SELECT DISTINCT ON (thread_id) thread_id, author
                FROM support_message
                ORDER BY thread_id, created_at DESC, id DESC
            ) last_message
            JOIN support_thread t ON t.id = last_message.thread_id
            WHERE t.status = 'OPEN' AND last_message.author = 'TEACHER'
            """, nativeQuery = true)
    long countOpenAwaitingAdmin();
}
