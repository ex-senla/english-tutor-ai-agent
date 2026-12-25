package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.Messages;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PERIOD;

/**
 * Смена пресета периода на экране прогресса: страница сбрасывается на первую; неизвестный payload
 * обрабатывается {@code CallbackDispatcher.otherwise} без изменения состояния/контекста (F9).
 */
public class PeriodCbStudentProgressTransition implements Transition<Action.Callback> {

    private final StudentProgressSupport support;

    private final CallbackDispatcher dispatcher;

    public PeriodCbStudentProgressTransition(StudentProgressSupport support) {
        this.support = support;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(ProgressPeriod.SEVEN_DAYS.code(),
                        (chat, callback) -> select(chat, callback, ProgressPeriod.SEVEN_DAYS))
                .exact(ProgressPeriod.THIRTY_DAYS.code(),
                        (chat, callback) -> select(chat, callback, ProgressPeriod.THIRTY_DAYS))
                .exact(ProgressPeriod.ALL_TIME.code(),
                        (chat, callback) -> select(chat, callback, ProgressPeriod.ALL_TIME))
                .otherwise(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult select(Chat chat, Action.Callback callback, ProgressPeriod period) {
        chat.put(PROGRESS_PERIOD, period);
        chat.put(PROGRESS_PAGE, 0);
        return support.render(chat, callback.messageId());
    }
}
