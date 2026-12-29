package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetype;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE;

@RequiredArgsConstructor
public class ExerciseCbAwaitingExerciseTypeTransition implements Transition<Action.Callback> {

    private final TopicFlowSupport topicFlowSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var exerciseType = ExerciseView.typeForPayload(callback.payload()).orElse(null);

        if (exerciseType == null) {
            return new ActionResult.TextResponse(CHOOSE_EXERCISE_TYPE);
        }
        if (!exerciseType.isGenerationAllowed()) {
            return ExerciseView.exerciseTypeUnavailable();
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
