package com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.REVIEW_PAGE;

/**
 * Вход в экран к повторению из меню ученика ({@code STUDENT_OPTIONS} + {@code review:open},
 * design D10): состояние {@code STUDENT_REVIEW}, страница 0, редактирование активного меню на
 * месте (#131). Неизвестный payload — {@code USE_BUTTONS_BELOW} без изменения состояния/контекста.
 */
public class OpenCbStudentOptionsTransition implements Transition<Action.Callback> {

    private final StudentReviewSupport support;

    private final CallbackDispatcher dispatcher;

    public OpenCbStudentOptionsTransition(StudentReviewSupport support) {
        this.support = support;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.REVIEW_OPEN, (chat, callback) -> open(chat, callback))
                .otherwise(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult open(Chat chat, Action.Callback callback) {
        chat.put(REVIEW_PAGE, 0);
        chat.updateState(ChatState.STUDENT_REVIEW);
        return support.render(chat, callback.messageId());
    }
}
