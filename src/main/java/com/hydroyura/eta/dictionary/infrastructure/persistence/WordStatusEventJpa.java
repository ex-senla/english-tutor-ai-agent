package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.dictionary.api.word.WordStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Append-only запись журнала переходов статуса слова. Приложение только вставляет строки:
 * методы изменения/удаления намеренно отсутствуют (структурный гард).
 */
@Entity
@Table(name = "word_info_status_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WordStatusEventJpa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "word_info_id", nullable = false)
    UUID wordInfoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    WordStatus status;

    @Column(name = "occurred_at", nullable = false)
    Instant occurredAt;

    WordStatusEventJpa(UUID wordInfoId, WordStatus status, Instant occurredAt) {
        this.wordInfoId = wordInfoId;
        this.status = status;
        this.occurredAt = occurredAt;
    }
}
