package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_SETUP_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;

@RequiredArgsConstructor
public class SelectionBackCbAwaitingExerciseWordSelectionTransition implements Transition<Action.Callback> {

    private final StudentOptionsSupport studentOptionsSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        chat.removeAll(EXERCISE_SETUP_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);

        var name = chat.getOrDefault(SELECTED_STUDENT_NAME, String.class, "?");
        return studentOptionsSupport.options(chat, callback.messageId(), name);
    }
}
