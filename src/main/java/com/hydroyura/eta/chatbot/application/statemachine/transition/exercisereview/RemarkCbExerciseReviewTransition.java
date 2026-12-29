package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseRemarkSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;
import lombok.RequiredArgsConstructor;

/**
 * Кнопка «Замечание» в ревью: переводит чат в состояние ввода свободного замечания.
 */
@RequiredArgsConstructor
public class RemarkCbExerciseReviewTransition implements Transition<Action.Callback> {

    private final ExerciseRemarkSupport remarkSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var unavailable = remarkSupport.rejectUnavailable(chat);
        if (unavailable.isPresent()) {
            return unavailable.get();
        }
        chat.updateState(ChatState.AWAITING_EXERCISE_REMARK);
        return ExerciseReviewView.remarkPrompt();
    }
}
