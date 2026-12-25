package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.admin.AdminView;

import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;

/**
 * Callback-переход раздела «Качество упражнений»: только для администратора; «🔙 Назад» правит то
 * же сообщение в меню админ-панели и чистит административные ключи сессии; неизвестный payload —
 * подсказка раздела без смены состояния.
 */
public class AdminFeedbackCbTransition implements Transition<Action.Callback> {

    private final AdminGuard adminGuard;

    private final CallbackDispatcher dispatcher;

    public AdminFeedbackCbTransition(AdminGuard adminGuard) {
        this.adminGuard = adminGuard;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.BACK, Callbacks.MENU, (chat, callback) -> {
                    chat.removeAll(ContextKey.ADMIN_SESSION_KEYS);
                    chat.updateState(ChatState.ADMIN_MENU);
                    return new ActionResult.EditMessageText(callback.messageId(), Messages.ADMIN_MENU,
                            AdminView.menuKeyboard());
                })
                .otherwise(new ActionResult.TextResponse(Messages.ADMIN_FEEDBACK_HINT))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        if (!adminGuard.isAdmin(chat)) {
            return new ActionResult.TextResponse(ADMIN_ACCESS_DENIED);
        }
        return dispatcher.dispatch(chat, callback);
    }
}
