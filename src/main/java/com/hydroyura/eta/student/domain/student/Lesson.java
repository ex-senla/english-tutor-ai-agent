package com.hydroyura.eta.student.domain.student;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import org.jmolecules.ddd.annotation.Association;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Identity;

@Getter
@Entity
public class Lesson {

    @Identity
    private LessonId id;

    @Association
    private StudentId studentId;

    private String name;

    @Association
    private List<WordInfoId> wordInfoIds = new ArrayList<>();

    private LessonStatus status;

    private Instant startedAt;

    private Instant endedAt;

    private Lesson() {
    }

    public static Lesson start(LessonId id, StudentId studentId, String name) {
        Objects.requireNonNull(id, "LessonId must not be null");
        Objects.requireNonNull(studentId, "StudentId must not be null");
        Objects.requireNonNull(name, "Name must not be null");

        var lesson = new Lesson();
        lesson.id = id;
        lesson.studentId = studentId;
        lesson.name = name;
        lesson.status = LessonStatus.ACTIVE;
        lesson.startedAt = Instant.now();
        return lesson;
    }

    /**
     * Восстанавливает {@link Lesson} из персистентного состояния (без генерации ID и меток времени).
     * Порядок слов сохраняется; дубликаты устраняются с сохранением первого вхождения.
     */
    public static Lesson restore(LessonId id, StudentId studentId, String name, List<WordInfoId> wordInfoIds,
            LessonStatus status, Instant startedAt, Instant endedAt) {
        var normalized = List.copyOf(wordInfoIds).stream()
                .distinct()
                .toList();
        var lesson = new Lesson();
        lesson.id = id;
        lesson.studentId = studentId;
        lesson.name = name;
        lesson.wordInfoIds = new ArrayList<>(normalized);
        lesson.status = status;
        lesson.startedAt = startedAt;
        lesson.endedAt = endedAt;
        return lesson;
    }

    public void addWord(WordInfoId wordInfoId) {
        Objects.requireNonNull(wordInfoId, "WordId must not be null");
        if (this.status != LessonStatus.ACTIVE) {
            throw new IllegalStateException("Lesson is not active");
        }
        if (!wordInfoIds.contains(wordInfoId)) {
            wordInfoIds.add(wordInfoId);
        }
    }

    public void end() {
        if (this.status != LessonStatus.ACTIVE) {
            throw new IllegalStateException("Lesson is not active");
        }
        this.status = LessonStatus.ENDED;
        this.endedAt = Instant.now();
    }

    public List<WordInfoId> getWordInfoIds() {
        return List.copyOf(wordInfoIds);
    }
}
