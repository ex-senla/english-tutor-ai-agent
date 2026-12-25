package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import java.util.List;
import java.util.stream.Collectors;

final class ExerciseJpaMapper {

    private final ObjectMapper objectMapper = new ObjectMapper();

    ExerciseJpa toEntity(Exercise domain) {
        var entity = new ExerciseJpa();
        entity.id = domain.getId().value();
        sync(entity, domain);
        return entity;
    }

    void sync(ExerciseJpa entity, Exercise domain) {
        entity.exerciseType = domain.getType();
        writeTopic(entity, domain.getTopic());
        entity.thematicTopic = domain.getThematicTopic();
        entity.status = domain.getStatus();
        entity.content = domain.getContent();
        entity.expectedAnswers = writeJson(domain.getExpectedAnswers());
        entity.items = writeJson(domain.getItems());
        var domainIds = domain.getWordInfoIds().stream()
                .map(WordInfoId::value)
                .collect(Collectors.toSet());
        entity.getWordInfoIds().removeIf(id -> !domainIds.contains(id));
        entity.getWordInfoIds().addAll(domainIds);
    }

    Exercise toDomain(ExerciseJpa entity) {
        var exercise = Exercise.create(
                new ExerciseId(entity.getId()),
                entity.getExerciseType(),
                readTopic(entity),
                entity.getThematicTopic(),
                entity.getWordInfoIds().stream().map(WordInfoId::new).collect(Collectors.toSet()));

        if (entity.getContent() != null) {
            exercise.setContent(entity.getContent());
        }
        exercise.setExpectedAnswers(readStrings(entity.getExpectedAnswers()));
        exercise.setItems(readItems(entity.getItems()));

        if (entity.getStatus() == ExerciseStatus.ANSWERED) {
            exercise.markAnswered();
        } else if (entity.getStatus() == ExerciseStatus.CHECKED) {
            exercise.markChecked();
        }
        return exercise;
    }

    private static final String REVIEW_TOPIC_MARKER = "review";

    private static void writeTopic(ExerciseJpa entity, ExerciseTopic topic) {
        switch (topic) {
            case CatalogTopic catalog -> {
                entity.topic = catalog.slug();
                entity.topicKind = TopicKind.CATALOG;
            }
            case CustomTopic custom -> {
                entity.topic = custom.name();
                entity.topicKind = TopicKind.CUSTOM;
            }
            case ReviewTopic ignored -> {
                entity.topic = REVIEW_TOPIC_MARKER;
                entity.topicKind = TopicKind.REVIEW;
            }
            case NoTopic ignored -> {
                entity.topic = "";
                entity.topicKind = TopicKind.NONE;
            }
        }
    }

    private static ExerciseTopic readTopic(ExerciseJpa entity) {
        var kind = entity.getTopicKind() == null ? TopicKind.CUSTOM : entity.getTopicKind();
        return switch (kind) {
            case CATALOG -> new CatalogTopic(entity.getTopic());
            case CUSTOM -> new CustomTopic(entity.getTopic());
            case REVIEW -> ReviewTopic.INSTANCE;
            case NONE -> NoTopic.INSTANCE;
        };
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize exercise JSON field", e);
        }
    }

    private List<String> readStrings(String json) {
        if (json == null) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize expectedAnswers JSON", e);
        }
    }

    private List<ExerciseItem> readItems(String json) {
        if (json == null) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize exercise items JSON", e);
        }
    }
}
