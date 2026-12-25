package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.word.DueWords;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-сервис слов к повторению (issue #102, design D4): порядок задаёт репозиторий
 * («дата ↑, значение без учёта регистра ↑, значение ↑, id ↑»), количество равно размеру списка.
 */
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FindDueWordsService implements FindDueWords {

    private final DictionaryRepository dictionaryRepository;

    @Override
    public DueWords execute(DictionaryId dictionaryId, LocalDate dueDate) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(dueDate, "dueDate must not be null");
        var words = dictionaryRepository.findDueWords(dictionaryId, dueDate).stream()
                .map(word -> new ReviewWordProjection(
                        word.getId(),
                        word.getWord().value(),
                        word.getTranslations(),
                        word.getPartOfSpeech(),
                        word.getStatus(),
                        word.getNextReviewAt()))
                .toList();
        return new DueWords(words, words.size());
    }
}
