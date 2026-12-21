package com.hydroyura.eta.chatbot.application.statemachine.transition.account;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;

public class AccountCbTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public AccountCbTransition(SupportCbAccountTransition support, SubscriptionsCbAccountTransition subscriptions,
            OnboardingCbAccountTransition onboarding, BackCbAccountTransition back,
            ProfileCbAccountTransition profile) {
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.SUPPORT, CallbackDispatcher.fromTransition(support))
                .exact(Callbacks.SUBSCRIPTIONS, CallbackDispatcher.fromTransition(subscriptions))
                .exact(Callbacks.ONBOARDING, CallbackDispatcher.fromTransition(onboarding))
                .exact(Callbacks.BACK, CallbackDispatcher.fromTransition(back))
                .exact(Callbacks.PROFILE, CallbackDispatcher.fromTransition(profile))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
