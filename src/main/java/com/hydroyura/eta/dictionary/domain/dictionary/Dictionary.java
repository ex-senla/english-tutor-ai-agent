package com.hydroyura.eta.dictionary.domain.dictionary;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import java.util.Objects;
import com.hydroyura.eta.dictionary.api.dictionary.WordAlreadyExistsException;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import com.hydroyura.eta.dictionary.domain.word.exception.WordNotFoundException;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

import java.util.List;
import java.util.Set;

@Getter
@AggregateRoot
@AllArgsConstructor
public final class Dictionary {

    @Identity
    private final DictionaryId id;

    private final Set<WordInfo> wordInfos;

    private String name;

    public void addWord(WordInfo wordInfo) {
        Objects.requireNonNull(wordInfo, "Word must not be null");
        if (wordInfos.stream().anyMatch(w -> w.getWord().value().equalsIgnoreCase(wordInfo.getWord().value()))) {
            throw new WordAlreadyExistsException(wordInfo.getWord().value());
        }
        this.wordInfos.add(wordInfo);
    }

    /**
     * Обновляет переводы и часть речи существующего слова (без учёта регистра),
     * не меняя статистику повторений.
     */
    public void updateWord(String wordValue, List<String> translations, PartOfSpeech partOfSpeech) {
        var existing = wordInfos.stream()
                .filter(w -> w.getWord().value().equalsIgnoreCase(wordValue))
                .findFirst()
                .orElseThrow(() -> new WordNotFoundException(wordValue));
        existing.updateTranslations(translations);
        existing.setPartOfSpeech(partOfSpeech);
    }
}
