package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;
import static com.hydroyura.eta.chatbot.view.Messages.NOTHING_TO_CANCEL;

@RequiredArgsConstructor
public class ImpersonationExitCmdActiveTransition implements Transition<Action.Command> {

    private final ActingTeacherResolver resolver;

    private final AdminGuard adminGuard;

    private final RecordAdminAudit recordAdminAudit;

    @Override
    public ActionResult transit(Chat chat, Action.Command command) {
        if (!resolver.isImpersonating(chat)) {
            return new ActionResult.TextResponse(NOTHING_TO_CANCEL);
        }

        var target = new TeacherId(UUID.fromString(chat.get(ACTING_TEACHER_ID, String.class)));
        var actor = adminGuard.actorTeacherId(chat)
                .orElseThrow(() -> new IllegalStateException(
                        "Admin teacher not found for chat " + chat.getId().chatId()));
        recordAdminAudit.record(new RecordAdminAuditCommand(
                actor,
                AdminAuditAction.IMPERSONATION_END,
                AdminAuditTargetType.TEACHER,
                target.value(),
                null));

        chat.remove(ACTING_TEACHER_ID);
        chat.updateState(ChatState.ADMIN_MENU);
        return AdminView.menu();
    }
}
