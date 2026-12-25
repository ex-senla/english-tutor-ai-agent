package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import lombok.RequiredArgsConstructor;

/**
 * «🔙 Назад» с детализации урока → экран прогресса с тем же периодом и той же страницей.
 */
@RequiredArgsConstructor
public class BackCbStudentProgressLessonTransition implements Transition<Action.Callback> {

    private final StudentProgressSupport support;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        chat.updateState(ChatState.STUDENT_PROGRESS);
        return support.render(chat, callback.messageId());
    }
}
