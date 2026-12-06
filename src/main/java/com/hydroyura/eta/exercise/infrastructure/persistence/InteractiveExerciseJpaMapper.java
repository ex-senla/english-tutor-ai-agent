package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveStatus;
import java.util.List;

final class InteractiveExerciseJpaMapper {

    private final ObjectMapper objectMapper = new ObjectMapper();

    InteractiveExerciseJpa toEntity(InteractiveExercise domain) {
        var entity = new InteractiveExerciseJpa();
        entity.id = domain.getId().value();
        sync(entity, domain);
        return entity;
    }

    void sync(InteractiveExerciseJpa entity, InteractiveExercise domain) {
        entity.exerciseId = domain.getExerciseId().value();
        entity.dictionaryId = domain.getDictionaryId().value();
        entity.teacherChatId = domain.getTeacherChatId();
        entity.studentName = domain.getStudentName();
        entity.tokenHash = domain.getTokenHash();
        entity.status = domain.getStatus();
        entity.createdAt = domain.getCreatedAt();
        entity.expiresAt = domain.getExpiresAt();
        entity.startedAt = domain.getStartedAt();
        entity.completedAt = domain.getCompletedAt();
        entity.attemptsUsed = domain.getAttemptsUsed();

        if (domain.getStatus() == InteractiveStatus.COMPLETED) {
            entity.finalItemResults = writeJson(domain.getFinalItemResults());
            entity.scorePercent = domain.getScorePercent();
            entity.passed = domain.isPassed();
        } else {
            entity.finalItemResults = null;
            entity.scorePercent = null;
            entity.passed = null;
        }
    }

    InteractiveExercise toDomain(InteractiveExerciseJpa entity) {
        return InteractiveExercise.restore(
                new InteractiveExerciseId(entity.getId()),
                new ExerciseId(entity.getExerciseId()),
                new DictionaryId(entity.getDictionaryId()),
                entity.getTeacherChatId(),
                entity.getStudentName(),
                entity.getTokenHash(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getStartedAt(),
                entity.getCompletedAt(),
                entity.getStatus(),
                entity.getAttemptsUsed(),
                readBooleanList(entity.getFinalItemResults()),
                entity.getScorePercent() == null ? 0 : entity.getScorePercent(),
                Boolean.TRUE.equals(entity.getPassed()),
                entity.getVersion());
    }

    private String writeJson(List<Boolean> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize final item results JSON", e);
        }
    }

    private List<Boolean> readBooleanList(String json) {
        if (json == null) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize final item results JSON", e);
        }
    }
}
