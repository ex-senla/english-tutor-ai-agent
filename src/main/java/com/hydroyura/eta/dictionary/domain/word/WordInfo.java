package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.word.exception.WordResetNotAllowedException;
import java.time.Instant;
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

    private final Instant createdAt;

    WordInfo(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount) {
        this(id, word, translations, partOfSpeech, targetRepetitions, currentRepetitions, resetCount, Instant.now());
    }

    WordInfo(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount, Instant createdAt) {
        this.id = id;
        this.word = word;
        this.translations = normalizeTranslations(translations);
        this.partOfSpeech = partOfSpeech;
        this.targetRepetitions = targetRepetitions;
        this.currentRepetitions = currentRepetitions;
        this.resetCount = resetCount;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /**
     * Восстанавливает {@link WordInfo} из персистентного состояния (без генерации ID и валидации).
     */
    public static WordInfo restore(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount) {
        return restore(id, word, translations, partOfSpeech, targetRepetitions, currentRepetitions, resetCount,
                Instant.now());
    }

    /**
     * Восстанавливает {@link WordInfo} из персистентного состояния с явной меткой создания.
     */
    public static WordInfo restore(WordInfoId id, Word word, List<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount, Instant createdAt) {
        return new WordInfo(id, word, translations, partOfSpeech, targetRepetitions,
                currentRepetitions, resetCount, createdAt);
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

    public void incrementRepetition() {
        this.currentRepetitions += 1;
    }

    public void resetLearning() {
        if (getStatus() != WordStatus.LEARNED) {
            throw new WordResetNotAllowedException(getStatus());
        }
        this.currentRepetitions = 0;
        this.resetCount += 1;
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
