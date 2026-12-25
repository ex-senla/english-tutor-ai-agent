package com.hydroyura.eta.dictionary.api.dictionary;

import com.hydroyura.eta.dictionary.api.word.DueWords;
import java.time.LocalDate;

/**
 * Read-порт слов к повторению: слова словаря с {@code nextReviewAt <= dueDate} в порядке
 * «дата ↑, значение без учёта регистра ↑» и их количество (issue #102, design D4).
 */
public interface FindDueWords {

    DueWords execute(DictionaryId dictionaryId, LocalDate dueDate);
}
