package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PERIOD;

/**
 * Вход в экран прогресса из карточки ученика: дефолтный пресет «30 дней», страница 1.
 */
@RequiredArgsConstructor
public class ProgressCbStudentDetailsTransition implements Transition<Action.Callback> {

    private final StudentProgressSupport support;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var result = support.renderFor(chat, StudentProgressSupport.DEFAULT_PERIOD, 0, callback.messageId());
        chat.put(PROGRESS_PERIOD, StudentProgressSupport.DEFAULT_PERIOD);
        chat.put(PROGRESS_PAGE, 0);
        chat.updateState(ChatState.STUDENT_PROGRESS);
        return result;
    }
}
