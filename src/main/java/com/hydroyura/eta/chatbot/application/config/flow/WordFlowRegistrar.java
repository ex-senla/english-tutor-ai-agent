package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingmanualtranslation.InputAwaitingManualTranslationTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingpos.PosCbAwaitingPosTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingtranslationchoice.PosChangeCbAwaitingTranslationChoiceTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingtranslationchoice.TranslationCbAwaitingTranslationChoiceTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.word.DedupCbAwaitingDedupTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.word.LessonWordSupport;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_DEDUP;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_MANUAL_TRANSLATION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_TRANSLATION_CHOICE;

@Component
@RequiredArgsConstructor
public class WordFlowRegistrar implements TransitionRegistrar {

    private final WordTranslator wordTranslator;

    private final LessonWordSupport lessonWordSupport;

    private final LlmRateLimitSupport rateLimitSupport;

    private final StudentQuery studentQuery;

    private final UpdateWordInDictionary updateWordInDictionary;

    @Override
    public void register(StateMachine stateMachine) {
        stateMachine.onCallback(AWAITING_POS, Callbacks.POS,
                new PosCbAwaitingPosTransition(wordTranslator, rateLimitSupport));
        stateMachine.onCallback(AWAITING_TRANSLATION_CHOICE, Callbacks.TRANSLATION,
                new TranslationCbAwaitingTranslationChoiceTransition(lessonWordSupport));
        stateMachine.onCallback(AWAITING_TRANSLATION_CHOICE, Callbacks.POS_CHANGE,
                new PosChangeCbAwaitingTranslationChoiceTransition());
        stateMachine.onInput(AWAITING_MANUAL_TRANSLATION,
                new InputAwaitingManualTranslationTransition(lessonWordSupport));
        stateMachine.onCallback(AWAITING_DEDUP, Callbacks.DEDUP,
                new DedupCbAwaitingDedupTransition(studentQuery, updateWordInDictionary));
    }
}
