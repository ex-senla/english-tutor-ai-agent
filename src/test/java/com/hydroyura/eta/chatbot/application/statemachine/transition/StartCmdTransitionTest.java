package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PENDING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StartCmdTransitionTest {

    private final ActiveMenuSupport activeMenuSupport = mock(ActiveMenuSupport.class);

    private final StartCmdTransition transition = new StartCmdTransition(activeMenuSupport);

    @BeforeEach
    void setUp() {
        when(activeMenuSupport.render(any())).thenReturn(MenuView.activeMenu());
    }

    @Test
    void shouldClearWordFlowKeysAndKeepSelectedStudent() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_TRANSLATION_CHOICE);
        chat.put(WORD_VALUE, "house");
        chat.put(WORD_POS, PartOfSpeech.NOUN);
        chat.putStringList(WORD_TRANSLATIONS, List.of("дом"));
        chat.put(SELECTED_STUDENT_ID, UUID.randomUUID().toString());
        chat.put(SELECTED_STUDENT_NAME, "Анна");
        chat.put(ACTIVE_LESSON_ID, UUID.randomUUID().toString());

        transition.transit(chat, new Action.Command("/start"));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.contextView()).doesNotContainKeys(WORD_VALUE.getValue(), WORD_POS.getValue(),
                WORD_TRANSLATIONS.getValue());
        assertThat(chat.contextView()).containsKeys(SELECTED_STUDENT_ID.getValue(), SELECTED_STUDENT_NAME.getValue(),
                ACTIVE_LESSON_ID.getValue());
    }

    @Test
    void shouldClearOnlyWordFlowKeysFromAdminStates() {
        for (var state : List.of(ChatState.ADMIN_MENU, ChatState.ADMIN_TEACHER_STUDENTS,
                ChatState.ADMIN_THREAD_VIEW)) {
            var chat = Chat.ofDefaults(new ChatId(1L));
            chat.updateState(state);
            chat.put(WORD_VALUE, "house");
            chat.put(SELECTED_STUDENT_ID, UUID.randomUUID().toString());
            chat.put(PENDING_STUDENT_NAME, "Иван");

            transition.transit(chat, new Action.Command("/start"));

            assertThat(chat.getState()).as("state from %s", state).isEqualTo(ChatState.ACTIVE);
            assertThat(chat.contextView()).doesNotContainKey(WORD_VALUE.getValue());
            assertThat(chat.contextView()).containsKeys(SELECTED_STUDENT_ID.getValue(),
                    PENDING_STUDENT_NAME.getValue());
        }
    }

    @Test
    void shouldAlwaysRemoveWordFlowKeys() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);
        chat.put(WORD_VALUE, "apple");

        transition.transit(chat, new Action.Command("/start"));

        assertThat(chat.contextView()).doesNotContainKey(WORD_VALUE.getValue());
    }
}
