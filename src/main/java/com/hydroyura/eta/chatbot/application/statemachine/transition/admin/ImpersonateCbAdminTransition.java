package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;

@RequiredArgsConstructor
public class ImpersonateCbAdminTransition implements Transition<Action.Callback> {

    private final AdminGuard adminGuard;

    private final ActiveMenuSupport activeMenuSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        if (!adminGuard.isAdmin(chat)) {
            return new ActionResult.TextResponse(com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED);
        }

        var teacherId = new TeacherId(UUID.fromString(callback.payload()
                .substring((com.hydroyura.eta.chatbot.view.Callbacks.IMPERSONATE + ":").length())));
        chat.put(ACTING_TEACHER_ID, teacherId.value().toString());
        chat.removeAll(ContextKey.TEACHER_BOUND_KEYS);
        chat.updateState(ChatState.ACTIVE);
        return activeMenuSupport.render(chat);
    }
}
