package com.hydroyura.eta.chatbot.application.statemachine.transition.studentsearch;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class StudentCbStudentSearchTransition implements Transition<Action.Callback> {

    private final ChatTeacherResolver resolver;

    private final StudentQuery studentQuery;

    private final StudentOptionsSupport studentOptionsSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return StudentSupport.selectStudentOrNotFound(resolver, studentQuery, studentOptionsSupport, chat,
                callback.payload(), callback.messageId());
    }
}
