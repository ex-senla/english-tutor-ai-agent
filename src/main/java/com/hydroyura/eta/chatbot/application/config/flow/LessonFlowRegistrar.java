package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.inlesson.FinishLessonInLessonTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.inlesson.HelpCmdInLessonTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.inlesson.InputInLessonTransition;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Commands;
import com.hydroyura.eta.dictionary.api.dictionary.CheckWord;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;

@Component
@RequiredArgsConstructor
public class LessonFlowRegistrar implements TransitionRegistrar {

    private final CheckWord checkWord;

    private final WordTranslator wordTranslator;

    private final FindActiveLesson findActiveLesson;

    private final EndLesson endLesson;

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    private final LlmRateLimitSupport rateLimitSupport;

    @Override
    public void register(StateMachine stateMachine) {
        var finishLessonInLessonTransition = new FinishLessonInLessonTransition(findActiveLesson, endLesson,
                studentQuery, findWords);

        stateMachine.onInput(IN_LESSON, new InputInLessonTransition(checkWord, wordTranslator, rateLimitSupport));
        stateMachine.onButton(IN_LESSON, Buttons.FINISH_LESSON, finishLessonInLessonTransition);
        stateMachine.onCommand(IN_LESSON, Commands.FINISH_LESSON, finishLessonInLessonTransition);
        stateMachine.onCommand(IN_LESSON, Commands.HELP, new HelpCmdInLessonTransition());
    }
}
