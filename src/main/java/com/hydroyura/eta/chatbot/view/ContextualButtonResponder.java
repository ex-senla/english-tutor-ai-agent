package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedButtonResponder;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.view.ContextualCommandResponder.REGISTRATION_STATES;
import static com.hydroyura.eta.chatbot.view.Messages.BUTTON_NOT_ACTIVE;

/**
 * Правило контекстного ответа на неактуальную inline- или reply-кнопку (issue #151, design D5).
 *
 * <p>Класс без состояния и зависимостей, поэтому в тестах создаётся через {@code new}. Ответ —
 * всегда информационный {@link ActionResult.TextResponse} без клавиатуры и без
 * {@code cleanupMessageId}, поэтому активное inline-меню и reply-клавиатура урока сохраняются
 * (R8 #131). В регистрационных состояниях ({@code INITIAL}, {@code AWAITING_REGISTRATION_NAME})
 * правило не применяется — поведение не меняется (#129).</p>
 */
@Component
public final class ContextualButtonResponder implements UnmatchedButtonResponder {

    @Override
    public Optional<ActionResult> respond(ChatState state, Action action) {
        if (Objects.isNull(state) || REGISTRATION_STATES.contains(state)) {
            return Optional.empty();
        }
        if (!(action instanceof Action.Callback) && !(action instanceof Action.Button)) {
            return Optional.empty();
        }
        return Optional.of(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE));
    }
}
