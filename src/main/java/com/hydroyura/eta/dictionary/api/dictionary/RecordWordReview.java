package com.hydroyura.eta.dictionary.api.dictionary;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.util.Set;

/**
 * Запись результатов повторения слов (issue #102, design D5): верные слова получают
 * {@code +1} повторение и дату по лестнице, неверные — дату «сегодня» без инкремента;
 * пересечение множеств трактуется в пользу верного исхода; слова вне множеств не меняются.
 * Одна транзакция для обоих наборов.
 */
public interface RecordWordReview {

    void execute(DictionaryId dictionaryId, Set<WordInfoId> correctWordIds, Set<WordInfoId> incorrectWordIds);
}
