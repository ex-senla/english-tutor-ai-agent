package com.hydroyura.eta.chatbot.application.statemachine.transition.active;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Композитный callback-переход быстрых кнопок главного меню (issue #128, design D2):
 * каждый payload {@code mainmenu:<действие>} делегируется ровно одному переходу-цели,
 * несовпавший payload даёт {@code USE_BUTTONS_BELOW} без обращения к переходам.
 */
class MainMenuCbActiveTransitionTest {

    private static final String USE_BUTTONS_BELOW = "Используйте кнопки ниже";

    @SuppressWarnings("unchecked")
    private final Transition<Action> studentList = mock(Transition.class);

    @SuppressWarnings("unchecked")
    private final Transition<Action> newStudent = mock(Transition.class);

    @SuppressWarnings("unchecked")
    private final Transition<Action> studentSearch = mock(Transition.class);

    @SuppressWarnings("unchecked")
    private final Transition<Action> account = mock(Transition.class);

    private final ActiveMenuSupport activeMenuSupport = mock(ActiveMenuSupport.class);

    private final MainMenuCbActiveTransition transition = new MainMenuCbActiveTransition(studentList, newStudent,
            studentSearch, account, activeMenuSupport);

    @Test
    void listPayloadShouldDelegateToStudentListTransition() {
        assertDelegates("mainmenu:list", studentList);
    }

    @Test
    void newPayloadShouldDelegateToNewStudentTransition() {
        assertDelegates("mainmenu:new", newStudent);
    }

    @Test
    void findPayloadShouldDelegateToStudentSearchTransition() {
        assertDelegates("mainmenu:find", studentSearch);
    }

    @Test
    void accountPayloadShouldDelegateToAccountTransition() {
        assertDelegates("mainmenu:account", account);
    }

    @Test
    void mainPayloadShouldRenderMainMenuWithReferenceMessageId() {
        var chat = chat();
        var callback = Action.callback("mainmenu:main", 5);
        var expected = new ActionResult.TextWithInlineKeyboard("🏠 Главное меню:", List.of());
        when(activeMenuSupport.render(chat, 5)).thenReturn(expected);

        var result = transition.transit(chat, callback);

        assertThat(result).isSameAs(expected);
        verify(activeMenuSupport).render(chat, 5);
        verifyNoInteractions(studentList, newStudent, studentSearch, account);
    }

    @Test
    void unmatchedPayloadShouldReturnUseButtonsBelow() {
        for (var raw : new String[]{"mainmenu",
                "mainmenu:bogus",
                "mainmenu:list:extra",
                "mainmenu:list:"}) {
            var chat = chat();
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = transition.transit(chat, Action.callback(raw, 5));

            assertThat(result).as(raw).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
            assertThat(chat.getState()).as(raw).isEqualTo(stateBefore);
            assertThat(chat.contextView()).as(raw).isEqualTo(contextBefore);
        }

        verifyNoInteractions(studentList, newStudent, studentSearch, account, activeMenuSupport);
    }

    private void assertDelegates(String raw, Transition<Action> target) {
        var chat = chat();
        var callback = Action.callback(raw, 5);
        var expected = new ActionResult.TextResponse("target:" + raw);
        when(target.transit(chat, callback)).thenReturn(expected);

        var result = transition.transit(chat, callback);

        assertThat(result).isSameAs(expected);
        verify(target).transit(chat, callback);
        for (var other : java.util.List.of(studentList, newStudent, studentSearch, account)) {
            if (other != target) {
                verifyNoInteractions(other);
            }
        }
        verifyNoInteractions(activeMenuSupport);
    }

    private static Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        return chat;
    }
}
