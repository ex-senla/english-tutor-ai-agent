package com.hydroyura.eta.chatbot.application.statemachine.transition.active;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;

import static com.hydroyura.eta.chatbot.view.Messages.ALREADY_REGISTERED;

/**
 * Команда {@code /register} в {@code ACTIVE}: учитель уже зарегистрирован — сообщаем об этом
 * и подсказываем вход в личный кабинет, не сбрасывая состояние.
 */
public class RegisterCmdActiveTransition implements Transition<Action.Command> {

    @Override
    public ActionResult transit(Chat chat, Action.Command command) {
        return new ActionResult.TextResponse(ALREADY_REGISTERED);
    }
}
