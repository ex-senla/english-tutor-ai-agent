package com.hydroyura.eta.dictionary.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.ReviewSchedule;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import com.hydroyura.eta.dictionary.domain.word.WordStatusEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка записи результатов повторения (issue #102, design D5):
 * верные слова — {@code +1} повторение и дата по лестнице, неверные — дата «сегодня» без
 * инкремента; пересечение множеств трактуется в пользу верного исхода, слова вне множеств
 * не изменяются.
 */
@RequiredArgsConstructor
@Slf4j
@Transactional
public class RecordWordReviewAttempt {

    private final DictionaryRepository dictionaryRepository;

    private final WordStatusEventRepository wordStatusEvents;

    private final Clock clock;

    public void execute(DictionaryId dictionaryId, Set<WordInfoId> correctWordIds,
            Set<WordInfoId> incorrectWordIds) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(correctWordIds, "correctWordIds must not be null");
        Objects.requireNonNull(incorrectWordIds, "incorrectWordIds must not be null");

        var dictionary = dictionaryRepository.findById(dictionaryId)
                .orElseThrow(() -> new DictionaryNotFoundException(dictionaryId));
        if (correctWordIds.isEmpty() && incorrectWordIds.isEmpty()) {
            return;
        }

        var wordsById = dictionary.getWordInfos().stream()
                .collect(Collectors.toMap(WordInfo::getId, Function.identity()));
        var today = ReviewSchedule.today(clock);
        var now = Instant.now();

        for (var wordInfoId : correctWordIds) {
            var wordInfo = wordsById.get(wordInfoId);
            if (wordInfo == null) {
                log.warn("Skipping correct review for missing word {}", wordInfoId);
                continue;
            }
            var statusBefore = wordInfo.getStatus();
            wordInfo.recordCorrectReview(today);
            var statusAfter = wordInfo.getStatus();
            if (statusBefore != statusAfter) {
                wordStatusEvents.append(wordInfoId, statusAfter, now);
            }
        }

        for (var wordInfoId : incorrectWordIds) {
            if (correctWordIds.contains(wordInfoId)) {
                continue;
            }
            var wordInfo = wordsById.get(wordInfoId);
            if (wordInfo == null) {
                log.warn("Skipping incorrect review for missing word {}", wordInfoId);
                continue;
            }
            wordInfo.recordIncorrectReview(today);
        }

        dictionaryRepository.save(dictionary);
    }
}
