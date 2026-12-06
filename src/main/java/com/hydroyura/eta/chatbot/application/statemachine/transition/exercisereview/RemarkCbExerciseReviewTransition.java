package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;

/**
 * Кнопка «Замечание» в ревью: переводит чат в состояние ввода свободного замечания.
 */
public class RemarkCbExerciseReviewTransition implements Transition<Action.Callback> {

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        chat.updateState(ChatState.AWAITING_EXERCISE_REMARK);
        return ExerciseReviewView.remarkPrompt();
    }
}
