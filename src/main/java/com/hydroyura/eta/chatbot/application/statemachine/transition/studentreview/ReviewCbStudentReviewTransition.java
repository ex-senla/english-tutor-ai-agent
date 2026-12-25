package com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;

/**
 * Диспетчер callback-ов экрана {@code STUDENT_REVIEW} (префикс {@code review}): страницы
 * ({@code review:page:prev|next}), «🎯 Повторить сейчас» ({@code review:now}) и «🔙 Назад»
 * ({@code review:back}); неизвестный payload — {@code USE_BUTTONS_BELOW} (#151, design D10).
 */
public class ReviewCbStudentReviewTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public ReviewCbStudentReviewTransition(PageCbStudentReviewTransition page,
            StartCbStudentReviewTransition start, BackCbStudentReviewTransition back) {
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.REVIEW_NOW, CallbackDispatcher.fromTransition(start))
                .exact(Callbacks.REVIEW_BACK, CallbackDispatcher.fromTransition(back))
                .exact(Callbacks.REVIEW_PAGE_TOKEN, Callbacks.PREV, CallbackDispatcher.fromTransition(page))
                .exact(Callbacks.REVIEW_PAGE_TOKEN, Callbacks.NEXT, CallbackDispatcher.fromTransition(page))
                .otherwise(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
