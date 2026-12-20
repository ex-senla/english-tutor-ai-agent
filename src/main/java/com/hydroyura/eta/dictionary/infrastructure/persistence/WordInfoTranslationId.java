package com.hydroyura.eta.dictionary.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Составной первичный ключ строки перевода слова: {@code (word_info_id, translation)}.
 */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class WordInfoTranslationId implements Serializable {

    @Column(name = "word_info_id", nullable = false)
    private UUID wordInfoId;

    @Column(name = "translation", nullable = false, length = 255)
    private String translation;

    WordInfoTranslationId(UUID wordInfoId, String translation) {
        this.wordInfoId = wordInfoId;
        this.translation = translation;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof WordInfoTranslationId other)) {
            return false;
        }
        return Objects.equals(wordInfoId, other.wordInfoId)
                && Objects.equals(translation, other.translation);
    }

    @Override
    public int hashCode() {
        return Objects.hash(wordInfoId, translation);
    }
}
