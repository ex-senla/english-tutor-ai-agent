package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminFeedbackCbTransitionTest {

    private final AdminGuard guard = mock(AdminGuard.class);

    private final AdminFeedbackCbTransition transition = new AdminFeedbackCbTransition(guard);

    @Test
    void backMenuShouldEditSameMessageIntoAdminMenuAndClearAdminSessionKeys() {
        when(guard.isAdmin(any())).thenReturn(true);
        var chat = chatWithAdminKeys();

        var result = transition.transit(chat, Action.callback("adm:back:menu", 42));

        assertThat(result).isEqualTo(new ActionResult.EditMessageText(42, Messages.ADMIN_MENU,
                AdminView.menuKeyboard()));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(chat.contextView()).doesNotContainKeys(ADMIN_SELECTED_TEACHER_ID.getValue(),
                ADMIN_SELECTED_TEACHER_NAME.getValue(), SUPPORT_THREAD_ID.getValue());
        assertThat(chat.contextView()).containsKey(SELECTED_STUDENT_ID.getValue());
    }

    @Test
    void nonAdminShouldBeDeniedWithoutStateChange() {
        when(guard.isAdmin(any())).thenReturn(false);
        var chat = chatWithAdminKeys();
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("adm:back:menu", 42));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.ADMIN_ACCESS_DENIED));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_FEEDBACK);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void unknownPayloadsShouldReturnHintWithoutMutatingChat() {
        when(guard.isAdmin(any())).thenReturn(true);
        for (var data : java.util.List.of("adm:bogus", "adm:back:main", "adm:back:feedback",
                "adm:imp:11111111-1111-1111-1111-111111111111")) {
            var chat = chatWithAdminKeys();
            var contextBefore = chat.contextView();

            var result = transition.transit(chat, Action.callback(data, 42));

            assertThat(result).as(data).isEqualTo(new ActionResult.TextResponse(Messages.ADMIN_FEEDBACK_HINT));
            assertThat(chat.getState()).as(data).isEqualTo(ChatState.ADMIN_FEEDBACK);
            assertThat(chat.contextView()).as(data).isEqualTo(contextBefore);
        }
    }

    private static Chat chatWithAdminKeys() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_FEEDBACK);
        chat.put(ADMIN_SELECTED_TEACHER_ID, "teacher-1");
        chat.put(ADMIN_SELECTED_TEACHER_NAME, "Teacher");
        chat.put(SUPPORT_THREAD_ID, "thread-1");
        chat.put(SELECTED_STUDENT_ID, "student-1");
        return chat;
    }
}
