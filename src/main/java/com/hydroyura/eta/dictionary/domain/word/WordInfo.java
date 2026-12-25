package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.word.exception.WordResetNotAllowedException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Identity;

@Getter
@Entity
public final class WordInfo {

    @Identity
    private final WordInfoId id;

    private final Word word;

    private List<String> translations;

    private PartOfSpeech partOfSpeech;

    private Integer targetRepetitions;

    private Integer currentRepetitions;

    private Integer resetCount;

    private LocalDate nextReviewAt;

    private final Instant createdAt;

    WordInfo(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount, LocalDate nextReviewAt) {
        this(id, word, translations, partOfSpeech, targetRepetitions, currentRepetitions, resetCount,
                nextReviewAt, Instant.now());
    }

    WordInfo(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount, LocalDate nextReviewAt, Instant createdAt) {
        this.id = id;
        this.word = word;
        this.translations = normalizeTranslations(translations);
        this.partOfSpeech = partOfSpeech;
        this.targetRepetitions = targetRepetitions;
        this.currentRepetitions = currentRepetitions;
        this.resetCount = resetCount;
        this.nextReviewAt = Objects.requireNonNull(nextReviewAt, "nextReviewAt must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /**
     * Восстанавливает {@link WordInfo} из персистентного состояния (без генерации ID и валидации).
     */
    public static WordInfo restore(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount, LocalDate nextReviewAt) {
        return restore(id, word, translations, partOfSpeech, targetRepetitions, currentRepetitions, resetCount,
                nextReviewAt, Instant.now());
    }

    /**
     * Восстанавливает {@link WordInfo} из персистентного состояния с явной меткой создания.
     */
    public static WordInfo restore(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount, LocalDate nextReviewAt, Instant createdAt) {
        return new WordInfo(id, word, translations, partOfSpeech, targetRepetitions,
                currentRepetitions, resetCount, nextReviewAt, createdAt);
    }

    public WordStatus getStatus() {
        if (currentRepetitions == null || targetRepetitions == null) {
            return WordStatus.NEW;
        }
        if (currentRepetitions >= targetRepetitions) {
            return WordStatus.LEARNED;
        }
        if (currentRepetitions > 0) {
            return WordStatus.IN_PROGRESS;
        }
        return WordStatus.NEW;
    }

    public void setPartOfSpeech(PartOfSpeech partOfSpeech) {
        Objects.requireNonNull(partOfSpeech, "PartOfSpeech must not be null");
        this.partOfSpeech = partOfSpeech;
    }

    /**
     * Заменяет переводы существующего слова (обновление при повторном вводе дубля).
     * Порядок сохраняется, дубликаты устраняются по первому вхождению.
     */
    public void updateTranslations(List<String> translations) {
        this.translations = normalizeTranslations(translations);
    }

    /**
     * Верный ответ: {@code currentRepetitions + 1} и дата следующего повторения по лестнице
     * интервалов от «сегодня» (issue #102, design D1).
     */
    public void recordCorrectReview(LocalDate today) {
        Objects.requireNonNull(today, "today must not be null");
        this.currentRepetitions += 1;
        this.nextReviewAt = ReviewSchedule.nextDate(today, this.currentRepetitions);
    }

    /**
     * Неверный ответ: дата следующего повторения — «сегодня», счётчик повторений не меняется
     * (issue #102, design D1).
     */
    public void recordIncorrectReview(LocalDate today) {
        this.nextReviewAt = Objects.requireNonNull(today, "today must not be null");
    }

    public void resetLearning(LocalDate today) {
        if (getStatus() != WordStatus.LEARNED) {
            throw new WordResetNotAllowedException(getStatus());
        }
        Objects.requireNonNull(today, "today must not be null");
        this.currentRepetitions = 0;
        this.resetCount += 1;
        this.nextReviewAt = today;
    }

    /**
     * Защитная копия упорядоченного списка переводов: порядок сохраняется, дубликаты
     * устраняются по первому вхождению, {@code null}-список и {@code null}-элементы
     * отвергаются {@link List#copyOf(java.util.Collection)}.
     */
    private static List<String> normalizeTranslations(List<String> translations) {
        Objects.requireNonNull(translations, "Translations must not be null");
        return List.copyOf(translations.stream().distinct().toList());
    }
}
