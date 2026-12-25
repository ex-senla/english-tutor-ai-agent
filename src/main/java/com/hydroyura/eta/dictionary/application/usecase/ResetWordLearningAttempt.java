package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.ReviewSchedule;
import com.hydroyura.eta.dictionary.domain.word.WordStatusEventRepository;
import com.hydroyura.eta.dictionary.domain.word.exception.WordNotFoundException;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка сброса изучения слова.
 */
@RequiredArgsConstructor
@Transactional
public class ResetWordLearningAttempt {

    private final DictionaryRepository dictionaryRepository;

    private final WordStatusEventRepository wordStatusEvents;

    private final Clock clock;

    public void execute(DictionaryId dictionaryId, WordInfoId wordInfoId) {
        var dictionary = dictionaryRepository.findById(dictionaryId)
                .orElseThrow(() -> new DictionaryNotFoundException(dictionaryId));

        var wordInfo = dictionary.getWordInfos().stream()
                .filter(word -> word.getId().equals(wordInfoId))
                .findFirst()
                .orElseThrow(() -> new WordNotFoundException(wordInfoId));

        wordInfo.resetLearning(ReviewSchedule.today(clock));
        dictionaryRepository.save(dictionary);
        wordStatusEvents.append(wordInfoId, WordStatus.NEW, Instant.now());
    }
}
