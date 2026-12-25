package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "word_info")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WordInfoJpa {

    @Id
    @Column(name = "id", nullable = false)
    UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dictionary_id", nullable = false)
    DictionaryJpa dictionary;

    @Column(name = "word_value", nullable = false)
    String wordValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "part_of_speech", nullable = false, length = 32)
    PartOfSpeech partOfSpeech;

    @Column(name = "target_repetitions", nullable = false)
    int targetRepetitions;

    @Column(name = "current_repetitions", nullable = false)
    int currentRepetitions;

    @Column(name = "reset_count", nullable = false)
    int resetCount;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "next_review_at", nullable = false)
    LocalDate nextReviewAt;

    @OneToMany(mappedBy = "wordInfo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    List<WordInfoTranslationJpa> translations = new ArrayList<>();

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof WordInfoJpa other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return id == null ? 0 : id.hashCode();
    }
}
