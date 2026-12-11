package com.hydroyura.eta.dictionary.domain.word;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.dictionary.domain.word.exception.WordResetNotAllowedException;
import java.util.Objects;
import java.util.Set;
import lombok.Getter;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Identity;

@Getter
@Entity
public final class WordInfo {

    @Identity
    private final WordInfoId id;

    private final Word word;

    private Set<String> translations;

    private PartOfSpeech partOfSpeech;

    private Integer targetRepetitions;

    private Integer currentRepetitions;

    private Integer resetCount;

    WordInfo(WordInfoId id, Word word, Set<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount) {
        this.id = id;
        this.word = word;
        this.translations = Set.copyOf(translations);
        this.partOfSpeech = partOfSpeech;
        this.targetRepetitions = targetRepetitions;
        this.currentRepetitions = currentRepetitions;
        this.resetCount = resetCount;
    }

    /**
     * Восстанавливает {@link WordInfo} из персистентного состояния (без генерации ID и валидации).
     */
    public static WordInfo restore(WordInfoId id, Word word, Set<String> translations,
            PartOfSpeech partOfSpeech, Integer targetRepetitions, Integer currentRepetitions,
            Integer resetCount) {
        return new WordInfo(id, word, translations, partOfSpeech, targetRepetitions,
                currentRepetitions, resetCount);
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
     */
    public void updateTranslations(Set<String> translations) {
        Objects.requireNonNull(translations, "Translations must not be null");
        this.translations = Set.copyOf(translations);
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
}
