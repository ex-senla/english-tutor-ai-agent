package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetype;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import java.util.Map;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE;

@RequiredArgsConstructor
public class ExerciseCbAwaitingExerciseTypeTransition implements Transition<Action.Callback> {

    private static final Map<String, ExerciseType> PAYLOAD_EXERCISE_TYPE_MAP = Map.of(
            Callbacks.FILL_IN_THE_BLANK, ExerciseType.FILL_IN_THE_BLANK,
            Callbacks.MULTIPLE_CHOICE, ExerciseType.MULTIPLE_CHOICE,
            Callbacks.OPEN_CLOZE, ExerciseType.OPEN_CLOZE,
            Callbacks.SENTENCE_TRANSFORMATION, ExerciseType.SENTENCE_TRANSFORMATION,
            Callbacks.MATCHING, ExerciseType.MATCHING
    );

    private final TopicFlowSupport topicFlowSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var exerciseType = PAYLOAD_EXERCISE_TYPE_MAP.get(callback.payload());

        if (exerciseType == null) {
            return new ActionResult.TextResponse(CHOOSE_EXERCISE_TYPE);
        }
        chat.put(EXERCISE_TYPE, exerciseType);
        if (exerciseType.usesLlm()) {
            chat.updateState(ChatState.AWAITING_EXERCISE_TOPIC);
            return topicFlowSupport.enterTopicSelection(chat, callback.messageId());
        }
        // Детерминированный тип без темы (issue #103, design D10): тема и тематика пропускаются.
        chat.put(EXERCISE_TOPIC, NoTopic.INSTANCE);
        chat.remove(EXERCISE_THEMATIC_TOPIC);
        return topicFlowSupport.enterWordSelection(chat);
    }

}
