package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class ExercisePersistenceRoundTripTest extends PostgresIntegrationTestBase {

    @Autowired
    private ExerciseRepository repository;

    @Test
    void shouldRoundTripExerciseWithItemsAndExpectedAnswers() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();

        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MULTIPLE_CHOICE,
                new CustomTopic("Topic"), "Travel", Set.of(wordA, wordB));
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("run", "travel"));
        exercise.setItems(List.of(
                new ExerciseItem("I ___ every day.", List.of("run", "walk", "jump"), "run"),
                new ExerciseItem("She ___ a lot.", List.of("travel", "stay", "leave"), "travel")));
        exercise.markAnswered();
        repository.save(exercise);

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        assertThat(loaded.getType()).isEqualTo(ExerciseType.MULTIPLE_CHOICE);
        assertThat(loaded.getTopic()).isEqualTo(new CustomTopic("Topic"));
        assertThat(loaded.getThematicTopic()).isEqualTo("Travel");
        assertThat(loaded.getContent()).isEqualTo("content");
        assertThat(loaded.getStatus()).isEqualTo(ExerciseStatus.ANSWERED);
        assertThat(loaded.getExpectedAnswers()).containsExactly("run", "travel");
        assertThat(loaded.getItems()).hasSize(2);
        assertThat(loaded.getItems().get(0).options()).containsExactly("run", "walk", "jump");
        assertThat(loaded.getItems().get(1).correctAnswer()).isEqualTo("travel");
        assertThat(loaded.getWordInfoIds()).containsExactlyInAnyOrder(wordA, wordB);
    }

    @Test
    void shouldRoundTripNullableThematicTopic() {
        var withoutThematic = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Topic"), null, Set.of());
        withoutThematic.setContent("content");
        withoutThematic.setExpectedAnswers(List.of("answer"));
        withoutThematic.setItems(List.of());
        withoutThematic.markChecked();
        repository.save(withoutThematic);

        var loaded = repository.findById(withoutThematic.getId()).orElseThrow();
        assertThat(loaded.getThematicTopic()).isNull();
        assertThat(loaded.getStatus()).isEqualTo(ExerciseStatus.CHECKED);
        assertThat(loaded.getExpectedAnswers()).containsExactly("answer");
    }

    @Test
    void shouldRoundTripCatalogTopic() {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, Set.of());
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("answer"));
        exercise.setItems(List.of());
        repository.save(exercise);

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        assertThat(loaded.getTopic()).isEqualTo(new CatalogTopic("present-simple"));
    }

    @Test
    void shouldRoundTripCustomTopic() {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Past Simple"), null, Set.of());
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("answer"));
        exercise.setItems(List.of());
        repository.save(exercise);

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        assertThat(loaded.getTopic()).isEqualTo(new CustomTopic("Past Simple"));
    }

    @Test
    void shouldRoundTripReviewTopicWithMarkerAndIgnoreStoredValueOnRead() {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                ReviewTopic.INSTANCE, null, Set.of());
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("go"));
        exercise.setItems(List.of());
        repository.save(exercise);

        assertThat(jdbcTemplate.queryForMap(
                "SELECT topic, topic_kind FROM exercise WHERE id = ?", exercise.getId().value()))
                .containsEntry("topic", "review")
                .containsEntry("topic_kind", "review");

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        assertThat(loaded.getTopic()).isEqualTo(ReviewTopic.INSTANCE);

        jdbcTemplate.update("UPDATE exercise SET topic = 'legacy-marker' WHERE id = ?", exercise.getId().value());
        assertThat(repository.findById(exercise.getId()).orElseThrow().getTopic()).isEqualTo(ReviewTopic.INSTANCE);
    }

    @Test
    void shouldRoundTripMatchingExerciseWithoutTopicAndWithSharedPool() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var pool = List.of("яблоко", "кот");
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                Set.of(wordA, wordB));
        exercise.setContent("1. apple\nA) кот\nB) яблоко\n2. cat\nA) кот\nB) яблоко");
        exercise.setExpectedAnswers(List.of("яблоко", "кот"));
        exercise.setItems(List.of(new ExerciseItem("apple", pool, "яблоко"),
                new ExerciseItem("cat", pool, "кот")));
        repository.save(exercise);

        assertThat(jdbcTemplate.queryForMap(
                "SELECT topic, topic_kind, exercise_type FROM exercise WHERE id = ?", exercise.getId().value()))
                .containsEntry("topic", "")
                .containsEntry("topic_kind", "none")
                .containsEntry("exercise_type", "MATCHING");

        var loaded = repository.findById(exercise.getId()).orElseThrow();
        assertThat(loaded.getType()).isEqualTo(ExerciseType.MATCHING);
        assertThat(loaded.getTopic()).isEqualTo(NoTopic.INSTANCE);
        assertThat(loaded.getItems()).hasSize(2);
        assertThat(loaded.getItems().get(0).sentence()).isEqualTo("apple");
        assertThat(loaded.getItems().get(0).options()).containsExactly("яблоко", "кот");
        assertThat(loaded.getItems().get(0).correctAnswer()).isEqualTo("яблоко");
        assertThat(loaded.getExpectedAnswers()).containsExactly("яблоко", "кот");
        assertThat(loaded.getWordInfoIds()).containsExactlyInAnyOrder(wordA, wordB);
    }

    @Test
    void shouldRoundTripNewLlmTypesWithoutSchemaChange() {
        for (var type : List.of(ExerciseType.OPEN_CLOZE, ExerciseType.SENTENCE_TRANSFORMATION)) {
            var exercise = Exercise.create(ExerciseId.generate(), type, new CatalogTopic("present-simple"), null,
                    Set.of());
            exercise.setContent("content");
            exercise.setExpectedAnswers(List.of("walks"));
            exercise.setItems(List.of(new ExerciseItem("She ___ to school every morning.", List.of(), "walks")));
            repository.save(exercise);

            assertThat(jdbcTemplate.queryForObject(
                    "SELECT exercise_type FROM exercise WHERE id = ?", String.class, exercise.getId().value()))
                    .isEqualTo(type.name());
            var loaded = repository.findById(exercise.getId()).orElseThrow();
            assertThat(loaded.getType()).isEqualTo(type);
            assertThat(loaded.getExpectedAnswers()).containsExactly("walks");
        }
    }

    @Test
    void shouldLoadLegacyTopicStringAsCustomTopic() {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO exercise (id, exercise_type, topic, topic_kind, status, content,
                        expected_answers, items, version)
                VALUES (?, 'FILL_IN_THE_BLANK', ?, 'custom', 'GENERATED', 'content',
                        '["answer"]'::jsonb, '[]'::jsonb, 0)
                """, id, "Tenses and Aspects › Present › Present Simple");

        var loaded = repository.findById(new ExerciseId(id)).orElseThrow();
        assertThat(loaded.getTopic()).isEqualTo(new CustomTopic("Tenses and Aspects › Present › Present Simple"));
        assertThat(loaded.getContent()).isEqualTo("content");
        assertThat(loaded.getExpectedAnswers()).containsExactly("answer");
    }
}
