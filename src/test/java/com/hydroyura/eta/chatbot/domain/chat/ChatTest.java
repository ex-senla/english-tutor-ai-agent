package com.hydroyura.eta.chatbot.domain.chat;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatTest {

    private Chat chat() {
        return Chat.ofDefaults(new ChatId(1L));
    }

    @Test
    void getWhenMatchingTypeShouldReturnValue() {
        var chat = chat();
        chat.put(ContextKey.SELECTED_STUDENT_NAME, "Anna");

        assertThat(chat.get(ContextKey.SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
    }

    @Test
    void getWhenKeyAbsentShouldReturnNull() {
        assertThat(chat().get(ContextKey.TOPIC_PAGE, Integer.class)).isNull();
    }

    @Test
    void getWhenTypeMismatchShouldThrowWithKeyAndActualType() {
        var chat = chat();
        chat.restoreContext(Map.of(ContextKey.TOPIC_PAGE.getValue(), "3"));

        assertThatThrownBy(() -> chat.get(ContextKey.TOPIC_PAGE, Integer.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.TOPIC_PAGE.name())
                .hasMessageContaining(String.class.getName());
    }

    @Test
    void getOrDefaultWhenKeyAbsentShouldReturnFallback() {
        assertThat(chat().getOrDefault(ContextKey.SELECTED_STUDENT_NAME, String.class, "?"))
                .isEqualTo("?");
    }

    @Test
    void getOrDefaultWhenKeyPresentMatchingShouldReturnStoredValue() {
        var chat = chat();
        chat.put(ContextKey.SELECTED_STUDENT_NAME, "Anna");

        assertThat(chat.getOrDefault(ContextKey.SELECTED_STUDENT_NAME, String.class, "?"))
                .isEqualTo("Anna");
    }

    @Test
    void getOrDefaultWhenKeyPresentButTypeMismatchShouldThrowInsteadOfFallback() {
        var chat = chat();
        chat.restoreContext(Map.of(ContextKey.TOPIC_PAGE.getValue(), "3"));

        assertThatThrownBy(() -> chat.getOrDefault(ContextKey.TOPIC_PAGE, Integer.class, 0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.TOPIC_PAGE.name());
    }

    @Test
    void getWithSubtypeValueShouldReturnSupertype() {
        var chat = chat();
        chat.put(ContextKey.EXERCISE_TOPIC, new CustomTopic("Past Simple"));

        assertThat(chat.get(ContextKey.EXERCISE_TOPIC, ExerciseTopic.class))
                .isEqualTo(new CustomTopic("Past Simple"));
    }

    @Test
    void putRemoveGetShouldReturnNull() {
        var chat = chat();
        chat.put(ContextKey.WORD_VALUE, "run");
        chat.remove(ContextKey.WORD_VALUE);

        assertThat(chat.get(ContextKey.WORD_VALUE, String.class)).isNull();
    }

    @Test
    void removeAllGroupShouldRemoveOnlyGroupKeys() {
        var chat = chat();
        chat.put(ContextKey.EXERCISE_TYPE, com.hydroyura.eta.exercise.api.exercise.ExerciseType.FILL_IN_THE_BLANK);
        chat.put(ContextKey.EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(ContextKey.EXERCISE_THEMATIC_TOPIC, "Travel");
        chat.put(ContextKey.SELECTED_STUDENT_NAME, "Anna");

        chat.removeAll(ContextKey.EXERCISE_SETUP_KEYS);

        assertThat(chat.contextView()).doesNotContainKeys(
                ContextKey.EXERCISE_TYPE.getValue(),
                ContextKey.EXERCISE_TOPIC.getValue(),
                ContextKey.EXERCISE_THEMATIC_TOPIC.getValue());
        assertThat(chat.get(ContextKey.SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
    }

    @Test
    void removeAllEveryGroupShouldPreserveActiveInlineMenuId() {
        var groups = List.of(
                ContextKey.TOPIC_NAVIGATION_KEYS,
                ContextKey.WORD_FLOW_KEYS,
                ContextKey.WORD_SELECTION_KEYS,
                ContextKey.EXERCISE_SETUP_KEYS,
                ContextKey.EXERCISE_FLOW_KEYS,
                ContextKey.ADMIN_SESSION_KEYS,
                ContextKey.TEACHER_BOUND_KEYS);

        for (var group : groups) {
            var chat = chat();
            chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 42);
            chat.removeAll(group);
            assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(42);
        }
    }

    @Test
    void clearShouldDropActiveInlineMenuId() {
        var chat = chat();
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 42);
        chat.clear();

        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isNull();
    }

    @Test
    void clearShouldRemoveAll() {
        var chat = chat();
        chat.put(ContextKey.WORD_VALUE, "run");
        chat.clear();

        assertThat(chat.contextView()).isEmpty();
    }

    @Test
    void putWhenNullKeyOrValueShouldThrowNpe() {
        var chat = chat();

        assertThatThrownBy(() -> chat.put(null, "x")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> chat.put(ContextKey.WORD_VALUE, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void putWhenTypeMismatchShouldThrowIllegalStateException() {
        var chat = chat();

        assertThatThrownBy(() -> chat.put(ContextKey.WORD_POS, "NOUN"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.WORD_POS.name());
    }

    @Test
    void putStringListGetStringListShouldRoundTrip() {
        var chat = chat();
        chat.putStringList(ContextKey.WORD_TRANSLATIONS, List.of("бег", "бежать"));

        assertThat(chat.getStringList(ContextKey.WORD_TRANSLATIONS)).containsExactly("бег", "бежать");
    }

    @Test
    void putStringSetGetStringSetShouldRoundTrip() {
        var chat = chat();
        chat.putStringSet(ContextKey.WORD_SELECTION, Set.of("1", "2"));

        assertThat(chat.getStringSet(ContextKey.WORD_SELECTION)).containsExactlyInAnyOrder("1", "2");
    }

    @Test
    void getStringListAndGetStringSetWhenKeyAbsentShouldReturnNull() {
        var chat = chat();

        assertThat(chat.getStringList(ContextKey.WORD_TRANSLATIONS)).isNull();
        assertThat(chat.getStringSet(ContextKey.WORD_SELECTION)).isNull();
    }

    @Test
    void putStringListWhenIncompatibleKeyShouldThrow() {
        var chat = chat();

        assertThatThrownBy(() -> chat.putStringList(ContextKey.SELECTED_STUDENT_ID, List.of("x")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.SELECTED_STUDENT_ID.name());
    }

    @Test
    void putStringSetWhenIncompatibleKeyShouldThrow() {
        var chat = chat();

        assertThatThrownBy(() -> chat.putStringSet(ContextKey.WORD_TRANSLATIONS, Set.of("x")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.WORD_TRANSLATIONS.name());
    }

    @Test
    void getStringListWhenStoredSetShouldThrow() {
        var chat = chat();
        chat.restoreContext(Map.of(ContextKey.WORD_TRANSLATIONS.getValue(), Set.of("x")));

        assertThatThrownBy(() -> chat.getStringList(ContextKey.WORD_TRANSLATIONS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.WORD_TRANSLATIONS.name());
    }

    @Test
    void getStringSetWhenStoredListShouldThrow() {
        var chat = chat();
        chat.restoreContext(Map.of(ContextKey.WORD_SELECTION.getValue(), List.of("x")));

        assertThatThrownBy(() -> chat.getStringSet(ContextKey.WORD_SELECTION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ContextKey.WORD_SELECTION.name());
    }

    @Test
    void putStringListOrSetWhenNullShouldThrowNpe() {
        var chat = chat();

        assertThatThrownBy(() -> chat.putStringList(null, List.of("x"))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> chat.putStringList(ContextKey.WORD_TRANSLATIONS, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> chat.putStringSet(null, Set.of("x"))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> chat.putStringSet(ContextKey.WORD_SELECTION, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void contextViewShouldReturnUnmodifiableStringKeyedSnapshot() {
        var chat = chat();
        chat.put(ContextKey.SELECTED_STUDENT_NAME, "Anna");

        var view = chat.contextView();
        assertThat(view).containsEntry(ContextKey.SELECTED_STUDENT_NAME.getValue(), "Anna");
        assertThatThrownBy(() -> view.put("other", "x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> view.remove(ContextKey.SELECTED_STUDENT_NAME.getValue()))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void restoreContextKnownKeysShouldRoundTrip() {
        var chat = chat();
        chat.putStringList(ContextKey.WORD_TRANSLATIONS, List.of("a", "b"));
        chat.put(ContextKey.WORD_POS, PartOfSpeech.NOUN);
        chat.put(ContextKey.TOPIC_PAGE, 2);

        var restored = chat();
        restored.restoreContext(chat.contextView());

        assertThat(restored.getStringList(ContextKey.WORD_TRANSLATIONS)).containsExactly("a", "b");
        assertThat(restored.get(ContextKey.WORD_POS, PartOfSpeech.class)).isEqualTo(PartOfSpeech.NOUN);
        assertThat(restored.get(ContextKey.TOPIC_PAGE, Integer.class)).isEqualTo(2);
    }

    @Test
    void restoreContextUnknownKeyShouldSkipAndKeepKnownKeys() {
        var chat = chat();

        chat.restoreContext(Map.of(
                ContextKey.SELECTED_STUDENT_NAME.getValue(), "Anna",
                "unknown-key", "value"));

        assertThat(chat.get(ContextKey.SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(chat.contextView()).doesNotContainKey("unknown-key");
    }
}
