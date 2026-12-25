package com.hydroyura.eta.dictionary.api.dictionary;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.util.Set;

/**
 * Read-порт прогресса словаря: срезы и выборки по журналу статусов слов без загрузки агрегата
 * {@code Dictionary}.
 */
public interface FindWordProgress {

    /**
     * Сводка прогресса словаря за период запроса. Для несуществующего словаря — нулевые срезы и
     * пустые списки.
     */
    WordProgressSummary findProgress(WordProgressQuery query);

    /**
     * Идентификаторы всех существующих слов словаря (для фильтрации битых ссылок уроков). Для
     * несуществующего словаря — пустой набор.
     */
    Set<WordInfoId> findWordIds(DictionaryId dictionaryId);
}
