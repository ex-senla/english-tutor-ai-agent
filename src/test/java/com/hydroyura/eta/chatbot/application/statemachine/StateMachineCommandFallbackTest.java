package com.hydroyura.eta.chatbot.application.statemachine;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedButtonResponder;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedCommandResponder;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit-тесты ветки {@link Action.Command} стейт-машины: приоритет перехода, фолбэк на
 * контекстный ответ, фолбэк на default-ответ и неизменность чата (issue #129, design D1/D2/D5).
 */
class StateMachineCommandFallbackTest {

    private static final ActionResult DEFAULT_RESPONSE = new ActionResult.TextResponse("default");

    private static final ActionResult CONTEXTUAL_RESPONSE = new ActionResult.TextResponse("ctx");

    private static final ActionResult TRANSITION_RESPONSE = new ActionResult.TextResponse("transition");

    private static final Transition<Action.Command> COMMAND_TRANSITION = (chat, command) -> TRANSITION_RESPONSE;

    private static final Transition<Action.Input> INPUT_TRANSITION = (chat, input) -> TRANSITION_RESPONSE;

    private final AtomicInteger responderCalls = new AtomicInteger();

    private final UnmatchedCommandResponder responder = (state, command) -> {
        responderCalls.incrementAndGet();
        return Optional.of(CONTEXTUAL_RESPONSE);
    };

    @Test
    void registeredTransitionShouldWinOverResponder() {
        var machine = machine(responder);
        machine.onCommand(ChatState.ACTIVE, "/find", COMMAND_TRANSITION);

        var chat = chat(ChatState.ACTIVE);
        var result = machine.applyAction(chat, new Action.Command("/find"));

        assertThat(result).isEqualTo(TRANSITION_RESPONSE);
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(responderCalls).hasValue(0);
    }

    @Test
    void unmatchedCommandShouldReturnContextualResponse() {
        var machine = machine(responder);
        var chat = chat(ChatState.STUDENT_OPTIONS);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.applyAction(chat, new Action.Command("/find"));

        assertThat(result).isEqualTo(CONTEXTUAL_RESPONSE);
        assertThat(result).isNotEqualTo(DEFAULT_RESPONSE);
        assertThat(responderCalls).hasValue(1);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void unmatchedCommandShouldFallBackToDefaultWhenResponderIsEmpty() {
        var machine = machine((state, command) -> Optional.empty());
        var chat = chat(ChatState.STUDENT_OPTIONS);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.applyAction(chat, new Action.Command("/foo"));

        assertThat(result).isSameAs(DEFAULT_RESPONSE);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void unmatchedNonCommandTriggersShouldNotConsultResponder() {
        var machine = machine(responder);
        var actions = List.<Action>of(
                new Action.Input("x"),
                Action.callback("bogus", 1),
                new Action.Button("кнопка"));

        for (var action : actions) {
            var chat = chat(ChatState.STUDENT_OPTIONS);

            var result = machine.applyAction(chat, action);

            assertThat(result).as("fallback for %s", action).isSameAs(DEFAULT_RESPONSE);
            assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        }
        assertThat(responderCalls).hasValue(0);
    }

    @Test
    void renderShouldReturnDefaultWithoutConsultingResponder() {
        var machine = machine(responder);
        var chat = chat(ChatState.ACTIVE);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.render(chat);

        assertThat(result).isSameAs(DEFAULT_RESPONSE);
        assertThat(responderCalls).hasValue(0);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void contextualResponseShouldNotChangeTransitionIntrospection() {
        var machine = machine(responder);
        machine.onCommand(ChatState.ACTIVE, "/find", COMMAND_TRANSITION);
        machine.onInput(ChatState.IN_LESSON, INPUT_TRANSITION);

        var countBefore = machine.transitionCount();
        var readyBefore = machine.isReady();

        machine.applyAction(chat(ChatState.STUDENT_OPTIONS), new Action.Command("/find"));
        machine.applyAction(chat(ChatState.STUDENT_OPTIONS), new Action.Command("/foo"));

        assertThat(countBefore).isEqualTo(2);
        assertThat(machine.transitionCount()).isEqualTo(countBefore);
        assertThat(machine.isReady()).isEqualTo(readyBefore).isTrue();
        assertThat(machine.hasCommand(ChatState.STUDENT_OPTIONS, "/find")).isFalse();
        assertThat(machine.hasCommand(ChatState.ACTIVE, "/find")).isTrue();
    }

    @Test
    void nullConstructorArgumentsShouldFailFast() {
        UnmatchedButtonResponder noOpButtonResponder = (state, action) -> Optional.empty();

        assertThatThrownBy(() -> new StateMachine(null, responder, noOpButtonResponder))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("defaultResponses");
        assertThatThrownBy(() -> new StateMachine(defaults(), null, noOpButtonResponder))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("unmatchedCommandResponder");
        assertThatThrownBy(() -> new StateMachine(defaults(), responder, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("unmatchedButtonResponder");
    }

    private StateMachine machine(UnmatchedCommandResponder responder) {
        return new StateMachine(defaults(), responder, (state, action) -> Optional.empty());
    }

    private static Map<ChatState, ActionResult> defaults() {
        var defaults = new EnumMap<ChatState, ActionResult>(ChatState.class);
        for (var state : ChatState.values()) {
            defaults.put(state, DEFAULT_RESPONSE);
        }
        return defaults;
    }

    private static Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 100);
        chat.put(ContextKey.PENDING_STUDENT_NAME, "Аня");
        chat.put(ContextKey.WORD_VALUE, "apple");
        return chat;
    }
}
