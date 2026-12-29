package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.Optional;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_NAVIGATION_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;

public final class ExerciseSetupGuard {

    private ExerciseSetupGuard() {
    }

    public static Optional<ActionResult> reject(Chat chat) {
        var type = chat.get(EXERCISE_TYPE, ExerciseType.class);
        if (type == null || type.isGenerationAllowed()) {
            return Optional.empty();
        }
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(TOPIC_NAVIGATION_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
        return Optional.of(ExerciseView.exerciseTypeUnavailable());
    }
}
