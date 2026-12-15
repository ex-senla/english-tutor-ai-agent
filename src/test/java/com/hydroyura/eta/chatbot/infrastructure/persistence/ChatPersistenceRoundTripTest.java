package com.hydroyura.eta.chatbot.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatRepository;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_INLINE_MENU_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static org.assertj.core.api.Assertions.assertThat;

class ChatPersistenceRoundTripTest extends PostgresIntegrationTestBase {

    @Autowired
    private ChatRepository repository;

    @Autowired
    private ChatService chatService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRoundTripChatWithTypedContext() {
        var exerciseId = new ExerciseId(UUID.randomUUID());
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        chat.putStringSet(WORD_SELECTION, Set.of("apple", "run"));
        chat.put(EXERCISE_TYPE, ExerciseType.MULTIPLE_CHOICE);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_ID, exerciseId);
        chat.put(WORD_POS, PartOfSpeech.NOUN);
        chat.putStringList(WORD_TRANSLATIONS, List.of("яблоко"));
        chat.put(TOPIC_PAGE, 3);
        repository.save(chat);

        var loaded = repository.findById(new ChatId(1L)).orElseThrow();
        assertThat(loaded.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        assertThat(loaded.getStringSet(WORD_SELECTION)).containsExactlyInAnyOrder("apple", "run");
        assertThat(loaded.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(ExerciseType.MULTIPLE_CHOICE);
        assertThat(loaded.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(loaded.get(EXERCISE_ID, ExerciseId.class)).isEqualTo(exerciseId);
        assertThat(loaded.get(WORD_POS, PartOfSpeech.class)).isEqualTo(PartOfSpeech.NOUN);
        assertThat(loaded.getStringList(WORD_TRANSLATIONS)).containsExactly("яблоко");
        assertThat(loaded.get(TOPIC_PAGE, Integer.class)).isEqualTo(3);
    }

    @Test
    void shouldRoundTripActiveInlineMenuId() {
        var chat = Chat.ofDefaults(new ChatId(11L));
        chat.put(ACTIVE_INLINE_MENU_ID, 42);
        repository.save(chat);

        clearSession();
        var loaded = repository.findById(new ChatId(11L)).orElseThrow();

        assertThat(loaded.get(ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(42);
        var json = jdbcTemplate.queryForObject("SELECT context::text FROM chat WHERE chat_id = 11", String.class);
        assertThat(json).contains("\"activeInlineMenuId\": {\"t\": \"int\", \"v\": 42}");
    }

    @Test
    void shouldRoundTripEmptyContext() {
        var chat = Chat.ofDefaults(new ChatId(2L));
        repository.save(chat);

        var loaded = repository.findById(new ChatId(2L)).orElseThrow();
        assertThat(loaded.getState()).isEqualTo(ChatState.INITIAL);
        assertThat(loaded.contextView()).isEmpty();
    }

    @Test
    void shouldOverwriteExistingKeys() {
        var chat = Chat.ofDefaults(new ChatId(3L));
        chat.put(SELECTED_STUDENT_NAME, "first");
        repository.save(chat);

        chat.put(SELECTED_STUDENT_NAME, "second");
        repository.save(chat);

        var loaded = repository.findById(new ChatId(3L)).orElseThrow();
        assertThat(loaded.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("second");
    }

    @Test
    void shouldNotCreateRowOnPlainFindById() {
        var count = jdbcTemplate.queryForObject("SELECT count(*) FROM chat WHERE chat_id = 999", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    void shouldCreateChatExactlyOnceViaChatService() {
        var first = chatService.getOrCreate(10L);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM chat WHERE chat_id = 10", Integer.class))
                .isZero();

        chatService.save(first);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM chat WHERE chat_id = 10", Integer.class))
                .isEqualTo(1);

        chatService.save(chatService.getOrCreate(10L));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM chat WHERE chat_id = 10", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void shouldSkipLegacyActingTeacherContextOnLoadAndWriteBackWithoutIt() {
        var legacyTeacherId = UUID.randomUUID();
        var studentId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO chat (chat_id, state, context) VALUES (?, ?, CAST(? AS jsonb))", 5L,
                "STUDENT_OPTIONS", "{\"actingTeacherId\":{\"t\":\"string\",\"v\":\"" + legacyTeacherId
                        + "\"},\"selectedStudentId\":{\"t\":\"string\",\"v\":\"" + studentId
                        + "\"},\"selectedStudentName\":{\"t\":\"string\",\"v\":\"Пётр\"}}");

        var loaded = repository.findById(new ChatId(5L)).orElseThrow();

        assertThat(loaded.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(loaded.contextView()).doesNotContainKey("actingTeacherId");
        assertThat(loaded.get(
                com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID, String.class))
                .isEqualTo(studentId.toString());
        assertThat(loaded.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Пётр");

        repository.save(loaded);

        var json = jdbcTemplate.queryForObject("SELECT context::text FROM chat WHERE chat_id = 5", String.class);
        assertThat(json).doesNotContain("actingTeacherId").contains("selectedStudentId");
    }

    @Test
    void shouldSkipNullContextValueOnRestore() {
        var chat = Chat.ofDefaults(new ChatId(4L));
        var raw = new LinkedHashMap<String, Object>();
        raw.put("topicMatchedSlug", null);
        raw.put("topicCanonicalName", "Past Simple");
        chat.restoreContext(raw);
        repository.save(chat);

        var loaded = repository.findById(new ChatId(4L)).orElseThrow();
        assertThat(loaded.contextView()).doesNotContainKey("topicMatchedSlug");
        assertThat(loaded.get(TOPIC_CANONICAL_NAME, String.class)).isEqualTo("Past Simple");
    }
}
