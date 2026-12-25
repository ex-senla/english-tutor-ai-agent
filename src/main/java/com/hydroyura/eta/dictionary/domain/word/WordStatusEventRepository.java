package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import java.time.Instant;

/**
 * Доменный порт append-only журнала переходов статуса слова.
 *
 * <p>Журнал только дополняется: порт не содержит операций изменения или удаления записей
 * (структурный гард {@code WordStatusEventAppendOnlyGuardTest}).</p>
 */
public interface WordStatusEventRepository {

    /**
     * Добавляет запись о статусе слова в момент {@code occurredAt}.
     */
    void append(WordInfoId wordInfoId, WordStatus status, Instant occurredAt);
}
