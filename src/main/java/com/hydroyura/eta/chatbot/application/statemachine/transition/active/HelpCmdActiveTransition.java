package com.hydroyura.eta.chatbot.application.statemachine.transition.active;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.help.HelpView;

/**
 * Команда {@code /help} в состоянии {@code ACTIVE} (issue #113, design D9): показывает экран
 * справки (текст онбординг-обзора, вход в обучающие ролики и возврат в главное меню), не меняя
 * состояние и контекст чата.
 */
public class HelpCmdActiveTransition implements Transition<Action.Command> {

    @Override
    public ActionResult transit(Chat chat, Action.Command command) {
        return HelpView.reference();
    }
}
