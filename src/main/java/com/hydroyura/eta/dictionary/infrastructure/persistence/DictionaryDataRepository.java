package com.hydroyura.eta.dictionary.infrastructure.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface DictionaryDataRepository extends JpaRepository<DictionaryJpa, UUID> {

    @Query("""
            SELECT d FROM DictionaryJpa d
            LEFT JOIN FETCH d.wordInfos w
            LEFT JOIN FETCH w.translations
            WHERE d.id = :id
            """)
    Optional<DictionaryJpa> findWithWordInfos(@Param("id") UUID id);

    /**
     * Один SQL: существование словаря (строка с {@code w = null} при отсутствии due-слов) и его
     * due-слова с переводами (issue #102, design D4, N+1 guard).
     */
    @Query("""
            SELECT DISTINCT d.id, w FROM DictionaryJpa d
            LEFT JOIN d.wordInfos w ON w.nextReviewAt <= :dueDate
            LEFT JOIN FETCH w.translations
            WHERE d.id = :id
            """)
    List<Object[]> findWithDueWords(@Param("id") UUID id, @Param("dueDate") LocalDate dueDate);
}
