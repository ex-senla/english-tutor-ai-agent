package com.hydroyura.eta.dictionary.domain.dictionary;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DictionaryRepository {

    Dictionary save(Dictionary dictionary);

    Optional<Dictionary> findById(DictionaryId id);

    /**
     * Слова словаря, срок повторения которых наступил ({@code nextReviewAt <= dueDate}), в порядке
     * «дата ↑, значение без учёта регистра ↑, значение ↑, id ↑» (issue #102, design D4).
     *
     * @throws com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException
     *                                                                                              если словарь не
     *                                                                                              найден
     */
    List<WordInfo> findDueWords(DictionaryId dictionaryId, LocalDate dueDate);
}
