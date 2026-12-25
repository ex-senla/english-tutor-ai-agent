package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;

/**
 * «🔙 Назад» с экрана прогресса → карточка того же ученика; ключи периода/страницы очищаются,
 * выбранный ученик сохраняется.
 */
@RequiredArgsConstructor
public class BackCbStudentProgressTransition implements Transition<Action.Callback> {

    private final StudentQuery studentQuery;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var result = StudentSupport.studentDetails(studentQuery, chat, callback.messageId());
        chat.removeAll(ContextKey.PROGRESS_KEYS);
        chat.updateState(ChatState.STUDENT_DETAILS);
        return result;
    }
}
