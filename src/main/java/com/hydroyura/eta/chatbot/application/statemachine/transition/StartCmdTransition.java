package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FLOW_KEYS;

/**
 * Универсальная команда «домой»: сбрасывает любое не-начальное состояние в {@code ACTIVE}
 * и показывает главное меню учителя текущего чата.
 *
 * <p>Урок не завершается и не создаётся (design D1); незавершённое слово очищается
 * (design D2).</p>
 */
public class StartCmdTransition implements Transition<Action.Command> {

    private final ActiveMenuSupport activeMenuSupport;

    public StartCmdTransition(ActiveMenuSupport activeMenuSupport) {
        this.activeMenuSupport = activeMenuSupport;
    }

    @Override
    public ActionResult transit(Chat chat, Action.Command command) {
        chat.removeAll(WORD_FLOW_KEYS);
        chat.updateState(ChatState.ACTIVE);
        return activeMenuSupport.render(chat);
    }
}
