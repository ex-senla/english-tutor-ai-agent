package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.word.WordStatusEventRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-адаптер append-only журнала статусов слов: только {@code persist}, без изменения и удаления
 * записей. Транзакция обязательна — событие пишется в той же транзакции, что и изменение слова.
 */
@Repository
public class JpaWordStatusEventRepository implements WordStatusEventRepository {

    private final EntityManager entityManager;

    public JpaWordStatusEventRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(WordInfoId wordInfoId, WordStatus status, Instant occurredAt) {
        Objects.requireNonNull(wordInfoId, "wordInfoId must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        // Сначала сбрасываем уже сохранённые изменения слова/словаря, чтобы к моменту вставки
        // события строка word_info существовала (FK word_info_status_event.word_info_id).
        entityManager.flush();
        entityManager.persist(new WordStatusEventJpa(wordInfoId.value(), status, occurredAt));
    }
}
