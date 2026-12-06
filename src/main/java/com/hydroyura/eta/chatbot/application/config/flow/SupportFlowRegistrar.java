package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.support.BackCbSupportTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.support.InputSupportTransition;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.SUPPORT;

@Component
@RequiredArgsConstructor
public class SupportFlowRegistrar implements TransitionRegistrar {

    private final AppendSupportMessage appendSupportMessage;

    private final FindSupportMessages findSupportMessages;

    private final ActiveMenuSupport activeMenuSupport;

    @Override
    public void register(StateMachine stateMachine) {
        stateMachine.onInput(SUPPORT, new InputSupportTransition(appendSupportMessage, findSupportMessages));
        stateMachine.onCallback(SUPPORT, Callbacks.SUPPORT, new BackCbSupportTransition(activeMenuSupport));
    }
}
