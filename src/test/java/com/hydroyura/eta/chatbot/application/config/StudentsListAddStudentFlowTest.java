package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PENDING_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;

class StudentsListAddStudentFlowTest {

    private StateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new StateMachineTestHarness().build(Map.of());
    }

    @Test
    void activeButtonShouldMoveToAwaitingStudentName() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);

        var result = stateMachine.applyAction(chat, new Action.Button(Buttons.NEW_STUDENT));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_NAME);
        assertThat(textOf(result)).isEqualTo(Messages.ENTER_NEW_STUDENT_NAME);
    }

    @Test
    void awaitingStudentNameInputShouldMoveToAwaitingStudentLevel() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_STUDENT_NAME);

        var result = stateMachine.applyAction(chat, new Action.Input("Anna"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL);
        assertThat(chat.get(PENDING_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(textOf(result)).isEqualTo(Messages.CHOOSE_LEVEL);
    }

    @Test
    void studentsListCallbackShouldMoveToAwaitingStudentName() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = stateMachine.applyAction(chat, Action.callback(Callbacks.NEW_STUDENT, 42));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_NAME);
        assertThat(textOf(result)).isEqualTo(Messages.ENTER_NEW_STUDENT_NAME);
    }

    @Test
    void studentsListButtonShouldMoveToAwaitingStudentName() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = stateMachine.applyAction(chat, new Action.Button(Buttons.NEW_STUDENT));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_NAME);
        assertThat(textOf(result)).isEqualTo(Messages.ENTER_NEW_STUDENT_NAME);
    }

    private String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            default -> "";
        };
    }
}
