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
            """)
    List<SupportThreadJpa> findByTeacherIdWithMessages(@Param("teacherId") UUID teacherId);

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
}
