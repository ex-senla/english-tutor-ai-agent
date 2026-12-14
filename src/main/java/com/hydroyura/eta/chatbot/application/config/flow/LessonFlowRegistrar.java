package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.inlesson.HelpCmdInLessonTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.inlesson.InputInLessonTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.FinishLessonTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.LessonCbTransition;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Commands;
import com.hydroyura.eta.dictionary.api.dictionary.CheckWord;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;

@Component
@RequiredArgsConstructor
public class LessonFlowRegistrar implements TransitionRegistrar {

    private final CheckWord checkWord;

    private final WordTranslator wordTranslator;

    private final LlmRateLimitSupport rateLimitSupport;

    private final ActiveLessonSupport activeLessonSupport;

    @Override
    public void register(StateMachine stateMachine) {
        var finishLessonTransition = new FinishLessonTransition(activeLessonSupport);
        var lessonCbTransition = new LessonCbTransition(activeLessonSupport);

        for (var state : ChatState.values()) {
            if (state == ChatState.INITIAL) {
                continue;
            }
            stateMachine.onCommand(state, Commands.FINISH_LESSON, finishLessonTransition);
            stateMachine.onButton(state, Buttons.FINISH_LESSON, finishLessonTransition);
            stateMachine.onCallback(state, Callbacks.LESSON, lessonCbTransition);
        }

        stateMachine.onInput(IN_LESSON, new InputInLessonTransition(checkWord, wordTranslator, rateLimitSupport));
        stateMachine.onCommand(IN_LESSON, Commands.HELP, new HelpCmdInLessonTransition());
    }
}
