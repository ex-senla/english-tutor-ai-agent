package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordCommand;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка обновления переводов существующего слова.
 */
@RequiredArgsConstructor
@Transactional
public class UpdateWordInDictionaryAttempt {

    private final DictionaryRepository dictionaryRepository;

    public void execute(UpdateWordCommand cmd) {
        var dictionary = dictionaryRepository.findById(cmd.dictionaryId())
                .orElseThrow(() -> new DictionaryNotFoundException(cmd.dictionaryId()));

        dictionary.updateWord(cmd.value(), cmd.translations(), cmd.partOfSpeech());
        dictionaryRepository.save(dictionary);
    }
}
