package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingregistrationname.InputAwaitingRegistrationNameTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.initial.DefaultCmdInitialTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.initial.RegisterCmdInitialTransition;
import com.hydroyura.eta.chatbot.view.Commands;
import com.hydroyura.eta.teacher.api.teacher.CompleteOnboarding;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_REGISTRATION_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.INITIAL;

@Component
@RequiredArgsConstructor
public class OnboardingFlowRegistrar implements TransitionRegistrar {

    private final RegisterTeacher registerTeacher;

    private final CompleteOnboarding completeOnboarding;

    private final ActiveMenuSupport activeMenuSupport;

    @Override
    public void register(StateMachine stateMachine) {
        var defaultCmdInitialTransition = new DefaultCmdInitialTransition();

        stateMachine.onCommand(INITIAL, Commands.REGISTER, new RegisterCmdInitialTransition());
        stateMachine.onCommand(INITIAL, Commands.START, defaultCmdInitialTransition);
        stateMachine.onCommand(INITIAL, Commands.HELP, defaultCmdInitialTransition);

        stateMachine.onInput(AWAITING_REGISTRATION_NAME,
                new InputAwaitingRegistrationNameTransition(registerTeacher, completeOnboarding, activeMenuSupport));
    }
}
