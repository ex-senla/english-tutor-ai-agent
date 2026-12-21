package com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class BackCbStudentDictionaryTransition implements Transition<Action.Callback> {

    private final StudentOptionsSupport studentOptionsSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        String name = chat.getOrDefault(ContextKey.SELECTED_STUDENT_NAME, String.class, "?");
        return studentOptionsSupport.options(chat, callback.messageId(), name);
    }
}
