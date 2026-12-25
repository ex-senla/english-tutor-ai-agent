package com.hydroyura.eta.chatbot.application.statemachine.transition.active;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.help.HelpView;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты команды {@code /help} в {@code ACTIVE} (issue #113, design D9): экран справки с
 * текстом онбординг-обзора, кнопкой роликов и возвратом в главное меню; состояние и контекст
 * чата не меняются.
 */
class HelpCmdActiveTransitionTest {

    private final HelpCmdActiveTransition transition = new HelpCmdActiveTransition();

    @Test
    void shouldReturnHelpReferenceWithoutChangingStateOrContext() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, new Action.Command("/help"));

        assertThat(result).isEqualTo(HelpView.reference());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                screen -> assertThat(screen.text()).isEqualTo(Messages.ONBOARDING_REVIEW));
        assertThat(chat.getState()).isEqualTo(stateBefore).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }
}
