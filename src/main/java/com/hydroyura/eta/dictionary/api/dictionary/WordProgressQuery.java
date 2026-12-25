package com.hydroyura.eta.dictionary.api.dictionary;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Запрос среза прогресса словаря за период: границы включительны
 * ({@code from ≤ occurred_at ≤ to}); пустая нижняя граница означает «Всё время».
 */
public record WordProgressQuery(
        DictionaryId dictionaryId,
        Optional<Instant> from,
        Instant to
) {

    public WordProgressQuery {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
    }
}
