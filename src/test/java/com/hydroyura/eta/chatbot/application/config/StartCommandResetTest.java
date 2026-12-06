package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StartCommandResetTest {

    private StateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new StateMachineTestHarness().build(Map.of());
    }

    @Test
    void startShouldResetToActiveFromStuckStates() {
        var stuckStates = List.of(
                ChatState.STUDENTS_LIST,
                ChatState.STUDENT_OPTIONS,
                ChatState.IN_LESSON,
                ChatState.AWAITING_STUDENT_NAME,
                ChatState.STUDENT_DETAILS);

        for (var state : stuckStates) {
            var chat = Chat.ofDefaults(new ChatId(1L));
            chat.updateState(state);

            var result = stateMachine.applyAction(chat, new Action.Command("/start"));

            assertThat(chat.getState()).as("state after /start from %s", state).isEqualTo(ChatState.ACTIVE);
            assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
            assertThat(textOf(result)).contains("Главное меню");
        }
    }

    @Test
    void startFromInitialShouldStayInitial() {
        var chat = Chat.ofDefaults(new ChatId(1L));

        var result = stateMachine.applyAction(chat, new Action.Command("/start"));

        assertThat(chat.getState()).isEqualTo(ChatState.INITIAL);
        assertThat(textOf(result)).isEqualTo(Messages.WELCOME);
    }

    private String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard) -> text;
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> text;
            default -> "";
        };
    }
}
