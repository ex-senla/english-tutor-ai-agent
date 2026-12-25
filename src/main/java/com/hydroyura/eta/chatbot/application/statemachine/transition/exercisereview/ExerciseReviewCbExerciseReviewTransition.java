package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;

import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;

/**
 * Композитный callback-переход ревью: диспатчит payload «одобрить»/«замечание»/«хорошо»/«плохо» в
 * соответствующие переходы.
 */
public class ExerciseReviewCbExerciseReviewTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public ExerciseReviewCbExerciseReviewTransition(ApproveCbExerciseReviewTransition approve,
            RemarkCbExerciseReviewTransition remark, RateCbExerciseReviewTransition good,
            RateCbExerciseReviewTransition bad) {
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.EXERCISE_REVIEW_APPROVE, CallbackDispatcher.fromTransition(approve))
                .exact(Callbacks.EXERCISE_REVIEW_REMARK, CallbackDispatcher.fromTransition(remark))
                .exact(Callbacks.EXERCISE_REVIEW_GOOD, CallbackDispatcher.fromTransition(good))
                .exact(Callbacks.EXERCISE_REVIEW_BAD, CallbackDispatcher.fromTransition(bad))
                .otherwise(new ActionResult.TextResponse(USE_BUTTONS_BELOW))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
