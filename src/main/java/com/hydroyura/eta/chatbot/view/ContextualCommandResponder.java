package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedCommandResponder;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.view.Messages.ALREADY_REGISTERED;
import static com.hydroyura.eta.chatbot.view.Messages.COMMAND_AVAILABLE_FROM_MAIN_MENU;

/**
 * Правило контекстного ответа на команду нативного меню, вызванную не со своего экрана
 * (issue #129).
 *
 * <p>Класс без состояния и зависимостей, поэтому в тестах создаётся через {@code new}. Ответ —
 * всегда информационный {@link ActionResult.TextResponse} без клавиатуры и без
 * {@code cleanupMessageId}, поэтому активное inline-меню и reply-клавиатура урока сохраняются
 * (R8 #131).</p>
 */
@Component
public final class ContextualCommandResponder implements UnmatchedCommandResponder {

    /**
     * Регистрационные состояния: поведение команд в них не меняется (R6), ответ с подсказкой
     * «Отправьте /start» там не показывается. Набор задан явно, а не через {@code ChatFlow}
     * (флоу — чистая метаданная состояния, см. {@code ChatFlowGuardTest}).
     */
    private static final Set<ChatState> REGISTRATION_STATES =
            EnumSet.of(ChatState.INITIAL, ChatState.AWAITING_REGISTRATION_NAME);

    @Override
    public Optional<ActionResult> respond(ChatState state, Action.Command command) {
        if (Objects.isNull(state) || REGISTRATION_STATES.contains(state)) {
            return Optional.empty();
        }
        if (Objects.isNull(command) || !MenuCommands.contains(command.command())) {
            return Optional.empty();
        }
        if (Commands.REGISTER.equals(command.command())) {
            return Optional.of(new ActionResult.TextResponse(ALREADY_REGISTERED));
        }
        return Optional.of(new ActionResult.TextResponse(
                COMMAND_AVAILABLE_FROM_MAIN_MENU.formatted(command.command())));
    }
}
