package com.hydroyura.eta.student.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Составной первичный ключ строки слова урока: {@code (lesson_id, word_info_id)}.
 */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class LessonWordId implements Serializable {

    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Column(name = "word_info_id", nullable = false)
    private UUID wordInfoId;

    LessonWordId(UUID lessonId, UUID wordInfoId) {
        this.lessonId = lessonId;
        this.wordInfoId = wordInfoId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LessonWordId other)) {
            return false;
        }
        return Objects.equals(lessonId, other.lessonId)
                && Objects.equals(wordInfoId, other.wordInfoId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lessonId, wordInfoId);
    }
}
