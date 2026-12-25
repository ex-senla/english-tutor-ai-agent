package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;

public class AdminMenuCbTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public AdminMenuCbTransition(TeachersCbAdminTransition teachers, ThreadsCbAdminTransition threads,
            FeedbackCbAdminMenuTransition feedback, BackCbAdminTransition back) {
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.TEACHERS, CallbackDispatcher.fromTransition(teachers))
                .exact(Callbacks.THREADS, CallbackDispatcher.fromTransition(threads))
                .exact(Callbacks.FEEDBACK, CallbackDispatcher.fromTransition(feedback))
                .exact(Callbacks.BACK, Callbacks.MAIN, CallbackDispatcher.fromTransition(back))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
