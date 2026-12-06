package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;

public class AdminTeacherStudentsCbTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public AdminTeacherStudentsCbTransition(ImpersonateCbAdminTransition impersonate, BackCbAdminTransition back) {
        this.dispatcher = CallbackDispatcher.builder()
                .subAction(Callbacks.IMPERSONATE, CallbackDispatcher.fromTransition(impersonate))
                .exact(Callbacks.BACK, Callbacks.TEACHERS, CallbackDispatcher.fromTransition(back))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
