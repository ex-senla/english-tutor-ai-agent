package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StartCmdTransition;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Commands;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StartFlowRegistrar implements TransitionRegistrar {

    private final ActiveMenuSupport activeMenuSupport;

    @Override
    public void register(StateMachine stateMachine) {
        var startTransition = new StartCmdTransition(activeMenuSupport);
        for (var state : ChatState.values()) {
            if (state == ChatState.INITIAL) {
                continue;
            }
            stateMachine.onCommand(state, Commands.START, startTransition);
        }
    }
}
