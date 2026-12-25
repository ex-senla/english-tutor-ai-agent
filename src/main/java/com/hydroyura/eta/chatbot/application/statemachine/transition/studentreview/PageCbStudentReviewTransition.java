package com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.REVIEW_PAGE;

/**
 * Пагинация списка слов к повторению ({@code review:page:prev|next}); неизвестный payload —
 * {@code USE_BUTTONS_BELOW} без изменения состояния/контекста (design D10, #151).
 */
public class PageCbStudentReviewTransition implements Transition<Action.Callback> {

    private final StudentReviewSupport support;

    private final CallbackDispatcher dispatcher;

    public PageCbStudentReviewTransition(StudentReviewSupport support) {
        this.support = support;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.REVIEW_PAGE_TOKEN, Callbacks.PREV, (chat, callback) -> page(chat, callback, -1))
                .exact(Callbacks.REVIEW_PAGE_TOKEN, Callbacks.NEXT, (chat, callback) -> page(chat, callback, 1))
                .otherwise(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult page(Chat chat, Action.Callback callback, int delta) {
        var next = Math.max(0, support.currentPage(chat) + delta);
        chat.put(REVIEW_PAGE, next);
        return support.render(chat, callback.messageId());
    }
}
