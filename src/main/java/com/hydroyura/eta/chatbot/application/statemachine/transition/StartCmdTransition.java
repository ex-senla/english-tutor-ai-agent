package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TEACHER_BOUND_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FLOW_KEYS;

/**
 * Универсальная команда «домой»: завершает имперсонацию (если активна), сбрасывает любое
 * не-начальное состояние в {@code ACTIVE} и показывает главное меню по реальной роли чата.
 *
 * <p>Урок не завершается и не создаётся (design D1); незавершённое слово (и при имперсонации
 * все ключи, привязанные к учителю) очищается (design D2).</p>
 */
public class StartCmdTransition implements Transition<Action.Command> {

    private final ActiveMenuSupport activeMenuSupport;

    public StartCmdTransition(ActiveMenuSupport activeMenuSupport) {
        this.activeMenuSupport = activeMenuSupport;
    }

    @Override
    public ActionResult transit(Chat chat, Action.Command command) {
        if (isImpersonating(chat)) {
            chat.removeAll(TEACHER_BOUND_KEYS);
        } else {
            chat.removeAll(WORD_FLOW_KEYS);
        }
        chat.remove(ACTING_TEACHER_ID);
        chat.updateState(ChatState.ACTIVE);
        return activeMenuSupport.render(chat);
    }

    private static boolean isImpersonating(Chat chat) {
        var actingTeacherId = chat.get(ACTING_TEACHER_ID, String.class);
        return actingTeacherId != null && !actingTeacherId.isBlank();
    }
}
