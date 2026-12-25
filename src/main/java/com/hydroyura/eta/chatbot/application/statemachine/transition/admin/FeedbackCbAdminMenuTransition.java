package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;

import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;

/**
 * Пункт «Качество упражнений» в меню админ-панели: только для администратора, read-only витрина
 * (переход в {@code ADMIN_FEEDBACK}). При отказе порт витрины не вызывается.
 */
public class FeedbackCbAdminMenuTransition implements Transition<Action.Callback> {

    private final ExerciseFeedbackQuery exerciseFeedbackQuery;

    private final AdminGuard adminGuard;

    public FeedbackCbAdminMenuTransition(ExerciseFeedbackQuery exerciseFeedbackQuery, AdminGuard adminGuard) {
        this.exerciseFeedbackQuery = exerciseFeedbackQuery;
        this.adminGuard = adminGuard;
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        if (!adminGuard.isAdmin(chat)) {
            return new ActionResult.TextResponse(ADMIN_ACCESS_DENIED);
        }
        chat.updateState(ChatState.ADMIN_FEEDBACK);
        return AdminView.feedback(exerciseFeedbackQuery.overview());
    }
}
