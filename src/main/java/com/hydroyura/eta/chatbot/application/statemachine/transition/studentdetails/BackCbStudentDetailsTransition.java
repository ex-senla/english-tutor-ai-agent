package com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;

@RequiredArgsConstructor
public class BackCbStudentDetailsTransition implements Transition<Action.Callback> {

    private final ChatTeacherResolver resolver;

    private final StudentQuery studentQuery;

    private final StudentOptionsSupport studentOptionsSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        var studentId = chat.get(SELECTED_STUDENT_ID, String.class);

        var studentIds = resolver.studentIds(chat.getId().chatId());
        var name = studentQuery.findStudentsByIds(studentIds).stream()
                .filter(s -> s.id().value().toString().equals(studentId))
                .map(StudentInfo::name)
                .findFirst()
                .orElse("?");

        chat.put(SELECTED_STUDENT_NAME, name);
        return studentOptionsSupport.options(chat, callback.messageId(), name);
    }

}
