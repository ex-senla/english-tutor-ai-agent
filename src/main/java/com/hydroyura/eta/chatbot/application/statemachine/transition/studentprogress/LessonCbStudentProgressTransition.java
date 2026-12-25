package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.students.StudentProgressView;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

/**
 * Открытие детализации завершённого урока со словом в порядке {@code position}; недоступный урок
 * (активный, чужой, несуществующий) и некорректный payload (F9) — информационный ответ без смены
 * состояния и контекста.
 */
@RequiredArgsConstructor
public class LessonCbStudentProgressTransition implements Transition<Action.Callback> {

    private final FindStudentProgress findStudentProgress;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var lessonId = parseLessonId(callback.payload());
        if (lessonId == null) {
            return new ActionResult.TextResponse(Messages.PROGRESS_LESSON_NOT_FOUND);
        }
        var studentId = StudentSupport.selectedStudentId(chat);
        var details = findStudentProgress.findLesson(studentId, lessonId);
        if (details.isEmpty()) {
            return new ActionResult.TextResponse(Messages.PROGRESS_LESSON_NOT_FOUND);
        }
        chat.updateState(ChatState.STUDENT_PROGRESS_LESSON);
        return StudentProgressView.lessonDetail(callback.messageId(), details.get());
    }

    private static LessonId parseLessonId(String payload) {
        try {
            return new LessonId(UUID.fromString(payload));
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }
}
