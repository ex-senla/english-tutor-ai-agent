package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.WordFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfoFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка добавления слова в словарь.
 *
 * <p>Вынесена в отдельный Spring-бин намеренно: {@code @Transactional}-прокси не перехватывает
 * self-invocation, поэтому повторяемая единица read → addWord → save должна вызываться через
 * другой бин, чтобы оптимистический конфликт всплывал при коммите попытки и был пойман
 * оркестратором {@link AddWordToDictionaryUseCase}.</p>
 */
@RequiredArgsConstructor
@Transactional
public class AddWordToDictionaryAttempt {

    private final DictionaryRepository dictionaryRepository;

    private final WordInfoFactory wordInfoFactory;

    private final WordFactory wordFactory;

    public WordInfoId execute(AddWordCommand cmd) {
        var dictionary = dictionaryRepository.findById(cmd.dictionaryId())
                .orElseThrow(() -> new DictionaryNotFoundException(cmd.dictionaryId()));

        var word = wordFactory.create(cmd.value());

        var wordInfo = wordInfoFactory.create(
                word,
                cmd.translations(),
                cmd.partOfSpeech()
        );

        dictionary.addWord(wordInfo);
        dictionaryRepository.save(dictionary);

        return wordInfo.getId();
    }
}
