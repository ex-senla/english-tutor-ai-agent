package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class LessonJpaMapper {

    LessonJpa toEntity(Lesson domain) {
        var entity = new LessonJpa();
        entity.id = domain.getId().value();
        sync(entity, domain);
        return entity;
    }

    void sync(LessonJpa entity, Lesson domain) {
        entity.studentId = domain.getStudentId().value();
        entity.name = domain.getName();
        entity.status = domain.getStatus();
        entity.startedAt = domain.getStartedAt();
        entity.endedAt = domain.getEndedAt();
        syncWords(entity, domain.getWordInfoIds());
    }

    // Порядок-независимый diff: сравнение по wordInfoId, а не по индексу в коллекции.
    // PK-колонки (lesson_id, word_info_id) не мутируются, поэтому перестановка — это только
    // UPDATE неключевой колонки position.
    private void syncWords(LessonJpa entity, List<WordInfoId> desired) {
        Map<UUID, Integer> positionByWordId = new LinkedHashMap<>();
        for (int i = 0; i < desired.size(); i++) {
            positionByWordId.put(desired.get(i).value(), i);
        }

        entity.getWords().removeIf(word -> !positionByWordId.containsKey(word.getWordInfoId()));

        Map<UUID, LessonWordJpa> byWordId = new LinkedHashMap<>();
        for (var word : entity.getWords()) {
            byWordId.put(word.getWordInfoId(), word);
        }

        for (int i = 0; i < desired.size(); i++) {
            var wordId = desired.get(i).value();
            var word = byWordId.get(wordId);
            if (word == null) {
                word = new LessonWordJpa(entity, wordId, i);
                entity.getWords().add(word);
                byWordId.put(wordId, word);
            }
            if (word.getPosition() != i) {
                word.setPosition(i);
            }
        }
    }

    Lesson toDomain(LessonJpa entity) {
        var wordInfoIds = entity.getWords().stream()
                .sorted(Comparator.comparingInt(LessonWordJpa::getPosition))
                .map(word -> new WordInfoId(word.getWordInfoId()))
                .toList();
        return Lesson.restore(
                new LessonId(entity.getId()),
                new StudentId(entity.getStudentId()),
                entity.getName(),
                wordInfoIds,
                entity.getStatus(),
                entity.getStartedAt(),
                entity.getEndedAt());
    }
}
