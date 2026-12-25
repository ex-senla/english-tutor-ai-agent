package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PAGE;

/**
 * Пагинация истории уроков на экране прогресса; неизвестный payload — {@code USE_BUTTONS_BELOW}
 * без изменения состояния/контекста (F9).
 */
public class PageCbStudentProgressTransition implements Transition<Action.Callback> {

    private final StudentProgressSupport support;

    private final CallbackDispatcher dispatcher;

    public PageCbStudentProgressTransition(StudentProgressSupport support) {
        this.support = support;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.PREV, (chat, callback) -> page(chat, callback, -1))
                .exact(Callbacks.NEXT, (chat, callback) -> page(chat, callback, 1))
                .otherwise(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult page(Chat chat, Action.Callback callback, int delta) {
        var next = Math.max(0, support.currentPage(chat) + delta);
        chat.put(PROGRESS_PAGE, next);
        return support.render(chat, callback.messageId());
    }
}
