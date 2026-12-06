package com.hydroyura.eta.chatbot.application.statemachine.transition.support;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.support.SupportView;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.AppendSupportMessageCommand;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageValidationException;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;

@RequiredArgsConstructor
public class InputSupportTransition implements Transition<Action.Input> {

    private final AppendSupportMessage appendSupportMessage;

    private final FindSupportMessages findSupportMessages;

    @Override
    public ActionResult transit(Chat chat, Action.Input input) {
        var threadId = threadId(chat);
        try {
            appendSupportMessage.append(new AppendSupportMessageCommand(threadId, SupportAuthor.TEACHER, input.text(),
                    null));
        } catch (SupportMessageValidationException e) {
            return new ActionResult.TextResponse(Messages.SUPPORT_MESSAGE_VALIDATION_FAILED);
        }
        return SupportView.sent(findSupportMessages.findByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE));
    }

    private SupportThreadId threadId(Chat chat) {
        var raw = Objects.requireNonNull(chat.get(SUPPORT_THREAD_ID, String.class),
                "supportThreadId must be present in chat context");
        return new SupportThreadId(UUID.fromString(raw));
    }
}
