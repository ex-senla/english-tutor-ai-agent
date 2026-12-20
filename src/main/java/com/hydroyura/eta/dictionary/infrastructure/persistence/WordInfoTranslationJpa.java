package com.hydroyura.eta.dictionary.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Строка перевода слова. Идентичность — пара {@code (word_info_id, translation)} (PK не меняется),
 * порядок переводов хранится в неключевой колонке {@code position}.
 */
@Entity
@Table(name = "word_info_translation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class WordInfoTranslationJpa {

    @EmbeddedId
    private WordInfoTranslationId id;

    @MapsId("wordInfoId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "word_info_id", nullable = false)
    private WordInfoJpa wordInfo;

    @Column(name = "position", nullable = false)
    private int position;

    WordInfoTranslationJpa(WordInfoJpa wordInfo, String translation, int position) {
        this.wordInfo = wordInfo;
        this.id = new WordInfoTranslationId(wordInfo.getId(), translation);
        this.position = position;
    }

    String getTranslation() {
        return id.getTranslation();
    }

    void setPosition(int position) {
        this.position = position;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof WordInfoTranslationJpa other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return id == null ? 0 : id.hashCode();
    }
}
