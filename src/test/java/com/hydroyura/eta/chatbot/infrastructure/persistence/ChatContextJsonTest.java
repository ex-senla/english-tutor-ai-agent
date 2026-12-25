package com.hydroyura.eta.chatbot.infrastructure.persistence;

import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatContextJsonTest {

    private final ChatContextJson converter = new ChatContextJson();

    @Test
    void shouldRoundTripAllRuntimeTypes() {
        var exerciseId = new ExerciseId(UUID.randomUUID());
        var context = new LinkedHashMap<String, Object>();
        context.put("string", "value");
        context.put("int", 42);
        context.put("str-list", List.of("a", "b"));
        context.put("str-set", Set.of("x", "y"));
        context.put("part-of-speech", PartOfSpeech.VERB);
        context.put("exercise-type", ExerciseType.FILL_IN_THE_BLANK);
        context.put("exercise-id", exerciseId);
        context.put("catalog-topic", new CatalogTopic("present-simple"));
        context.put("custom-topic", new CustomTopic("Past Simple"));
        context.put("progress-period", ProgressPeriod.SEVEN_DAYS);

        var result = converter.read(converter.write(context));

        assertThat(result.get("string")).isEqualTo("value");
        assertThat(result.get("int")).isEqualTo(42);
        assertThat((List<String>) result.get("str-list")).containsExactly("a", "b");
        assertThat((Set<String>) result.get("str-set")).containsExactlyInAnyOrder("x", "y");
        assertThat(result.get("part-of-speech")).isEqualTo(PartOfSpeech.VERB);
        assertThat(result.get("exercise-type")).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(result.get("exercise-id")).isEqualTo(exerciseId);
        assertThat(result.get("catalog-topic")).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(result.get("custom-topic")).isEqualTo(new CustomTopic("Past Simple"));
        assertThat(result.get("progress-period")).isEqualTo(ProgressPeriod.SEVEN_DAYS);
    }

    @Test
    void shouldPreserveWordTranslationsOrderAcrossChatContextRoundTrip() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.putStringList(ContextKey.WORD_TRANSLATIONS, List.of("плод", "фрукт", "яблоко"));

        var restored = Chat.ofDefaults(new ChatId(1L));
        restored.restoreContext(converter.read(converter.write(chat.contextView())));

        assertThat(restored.getStringList(ContextKey.WORD_TRANSLATIONS))
                .containsExactly("плод", "фрукт", "яблоко");
    }

    @Test
    void shouldReadAndWriteActiveInlineMenuIdAsInt() {
        var context = new LinkedHashMap<String, Object>();
        context.put("activeInlineMenuId", 42);

        assertThat(converter.write(context)).isEqualTo("{\"activeInlineMenuId\":{\"t\":\"int\",\"v\":42}}");
        assertThat(converter.read("{\"activeInlineMenuId\":{\"t\":\"int\",\"v\":42}}").get("activeInlineMenuId"))
                .isEqualTo(42);
    }

    @Test
    void shouldRoundTripReviewTopicAndReviewPage() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ContextKey.EXERCISE_TOPIC, ReviewTopic.INSTANCE);
        chat.put(ContextKey.REVIEW_PAGE, 2);

        var restored = Chat.ofDefaults(new ChatId(1L));
        restored.restoreContext(converter.read(converter.write(chat.contextView())));

        assertThat(restored.get(ContextKey.EXERCISE_TOPIC, com.hydroyura.eta.exercise.api.exercise.ExerciseTopic.class))
                .isEqualTo(ReviewTopic.INSTANCE);
        assertThat(restored.get(ContextKey.REVIEW_PAGE, Integer.class)).isEqualTo(2);
    }

    @Test
    void shouldRoundTripNoTopicWithDedicatedTag() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ContextKey.EXERCISE_TOPIC, NoTopic.INSTANCE);

        var json = converter.write(chat.contextView());
        assertThat(json).contains("\"no-topic\"");
        var restored = Chat.ofDefaults(new ChatId(1L));
        restored.restoreContext(converter.read(json));

        assertThat(restored.get(ContextKey.EXERCISE_TOPIC,
                com.hydroyura.eta.exercise.api.exercise.ExerciseTopic.class)).isEqualTo(NoTopic.INSTANCE);
        assertThat(converter.read("{\"exerciseTopic\":{\"t\":\"no-topic\",\"v\":true}}")
                .get("exerciseTopic")).isEqualTo(NoTopic.INSTANCE);
    }

    @Test
    void shouldReadOldContextWithoutReviewTopicTag() {
        var result = converter.read("{\"exerciseTopic\":{\"t\":\"catalog-topic\",\"v\":\"present-simple\"}}");

        assertThat(result.get("exerciseTopic")).isEqualTo(new CatalogTopic("present-simple"));
    }

    @Test
    void shouldReadContextWithoutActiveInlineMenuId() {
        var result = converter.read("{\"selectedStudentName\":{\"t\":\"string\",\"v\":\"Анна\"}}");

        assertThat(result).doesNotContainKey("activeInlineMenuId");
        assertThat(result.get("selectedStudentName")).isEqualTo("Анна");
    }

    @Test
    void shouldSkipNullValues() {
        var context = new LinkedHashMap<String, Object>();
        context.put("nullable", null);
        context.put("string", "value");

        var result = converter.read(converter.write(context));

        assertThat(result).doesNotContainKey("nullable");
        assertThat(result.get("nullable")).isNull();
        assertThat(result.get("string")).isEqualTo("value");
    }

    @Test
    void shouldRoundTripEmptyContext() {
        assertThat(converter.read(converter.write(Map.of()))).isEmpty();
    }

    @Test
    void shouldFailFastOnUnknownValueType() {
        var context = Map.<String, Object>of("value", 1.5d);

        assertThatThrownBy(() -> converter.write(context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unsupported chat context value type");
    }

    @Test
    void shouldSkipUnknownTagOnRead() {
        var result = converter.read("{\"key\":{\"t\":\"unknown-tag\",\"v\":1}}");

        assertThat(result).isEmpty();
    }

    @Test
    void shouldSkipUnknownPartOfSpeechNameOnRead() {
        var result = converter.read("{\"wordPos\":{\"t\":\"part-of-speech\",\"v\":\"NOT_A_POS\"}}");

        assertThat(result).doesNotContainKey("wordPos");
    }

    @Test
    void shouldSkipUnknownExerciseTypeNameOnRead() {
        var result = converter.read("{\"exerciseType\":{\"t\":\"exercise-type\",\"v\":\"NOT_A_TYPE\"}}");

        assertThat(result).doesNotContainKey("exerciseType");
    }

    @Test
    void shouldReadOldFormatRecordFully() {
        var exerciseId = new ExerciseId(UUID.randomUUID());
        var json = "{"
                + "\"string\":{\"t\":\"string\",\"v\":\"value\"},"
                + "\"int\":{\"t\":\"int\",\"v\":42},"
                + "\"str-list\":{\"t\":\"str-list\",\"v\":[\"a\",\"b\"]},"
                + "\"str-set\":{\"t\":\"str-set\",\"v\":[\"x\",\"y\"]},"
                + "\"part-of-speech\":{\"t\":\"part-of-speech\",\"v\":\"VERB\"},"
                + "\"exercise-type\":{\"t\":\"exercise-type\",\"v\":\"FILL_IN_THE_BLANK\"},"
                + "\"exercise-id\":{\"t\":\"exercise-id\",\"v\":\"" + exerciseId.value() + "\"},"
                + "\"catalog-topic\":{\"t\":\"catalog-topic\",\"v\":\"present-simple\"},"
                + "\"custom-topic\":{\"t\":\"custom-topic\",\"v\":\"Past Simple\"}"
                + "}";

        var result = converter.read(json);

        assertThat(result.get("string")).isEqualTo("value");
        assertThat(result.get("int")).isEqualTo(42);
        assertThat((List<String>) result.get("str-list")).containsExactly("a", "b");
        assertThat((Set<String>) result.get("str-set")).containsExactlyInAnyOrder("x", "y");
        assertThat(result.get("part-of-speech")).isEqualTo(PartOfSpeech.VERB);
        assertThat(result.get("exercise-type")).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(result.get("exercise-id")).isEqualTo(exerciseId);
        assertThat(result.get("catalog-topic")).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(result.get("custom-topic")).isEqualTo(new CustomTopic("Past Simple"));
    }

    @Test
    void shouldRoundTripProgressPeriodAndPage() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ContextKey.PROGRESS_PERIOD, ProgressPeriod.SEVEN_DAYS);
        chat.put(ContextKey.PROGRESS_PAGE, 2);

        var json = converter.write(chat.contextView());
        var restored = Chat.ofDefaults(new ChatId(1L));
        restored.restoreContext(converter.read(json));

        assertThat(json).contains("\"progress-period\"", "\"SEVEN_DAYS\"");
        assertThat(restored.get(ContextKey.PROGRESS_PERIOD, ProgressPeriod.class))
                .isEqualTo(ProgressPeriod.SEVEN_DAYS);
        assertThat(restored.getOrDefault(ContextKey.PROGRESS_PAGE, Integer.class, 0)).isEqualTo(2);
    }

    @Test
    void shouldSkipUnknownProgressPeriodNameOnRead() {
        var result = converter.read("{\"progressPeriod\":{\"t\":\"progress-period\",\"v\":\"UNKNOWN\"}}");

        assertThat(result).doesNotContainKey("progressPeriod");
    }

    @Test
    void shouldWriteIdenticalWireFormat() {
        var context = new LinkedHashMap<String, Object>();
        context.put("wordPos", PartOfSpeech.NOUN);
        context.put("exerciseType", ExerciseType.FILL_IN_THE_BLANK);
        context.put("topicPage", 3);

        assertThat(converter.write(context))
                .isEqualTo("{\"wordPos\":{\"t\":\"part-of-speech\",\"v\":\"NOUN\"},"
                        + "\"exerciseType\":{\"t\":\"exercise-type\",\"v\":\"FILL_IN_THE_BLANK\"},"
                        + "\"topicPage\":{\"t\":\"int\",\"v\":3}}");
    }
}
