package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;

public class AdminThreadViewCbTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public AdminThreadViewCbTransition(CloseCbAdminThreadViewTransition close, BackCbAdminTransition back) {
        this.dispatcher = CallbackDispatcher.builder()
                .subAction(Callbacks.CLOSE_THREAD, CallbackDispatcher.fromTransition(close))
                .exact(Callbacks.BACK, Callbacks.THREADS, CallbackDispatcher.fromTransition(back))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
