package com.hydroyura.eta.student.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Строка слова урока. Идентичность — пара {@code (lesson_id, word_info_id)} (PK не меняется),
 * порядок слов урока хранится в неключевой колонке {@code position}.
 */
@Entity
@Table(name = "lesson_word_info")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class LessonWordJpa {

    @EmbeddedId
    private LessonWordId id;

    @MapsId("lessonId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id", nullable = false)
    private LessonJpa lesson;

    @Column(name = "position", nullable = false)
    private int position;

    LessonWordJpa(LessonJpa lesson, UUID wordInfoId, int position) {
        this.lesson = lesson;
        this.id = new LessonWordId(lesson.getId(), wordInfoId);
        this.position = position;
    }

    UUID getWordInfoId() {
        return id.getWordInfoId();
    }

    void setPosition(int position) {
        this.position = position;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LessonWordJpa other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return id == null ? 0 : id.hashCode();
    }
}
