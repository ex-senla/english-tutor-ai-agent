package com.hydroyura.eta.chatbot.application.statemachine;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedButtonResponder;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit-тесты ветки {@link Action.Callback}/{@link Action.Button} стейт-машины: приоритет
 * перехода, контекстный ответ на известную кнопку без перехода, фолбэк на default-ответ и
 * неизменность чата (issue #151, design D4).
 */
class StateMachineButtonFallbackTest {

    private static final ActionResult DEFAULT_RESPONSE = new ActionResult.TextResponse("default");

    private static final ActionResult CONTEXTUAL_RESPONSE = new ActionResult.TextResponse("ctx");

    private static final ActionResult TRANSITION_RESPONSE = new ActionResult.TextResponse("transition");

    private static final Transition<Action.Callback> CALLBACK_TRANSITION = (chat, callback) -> TRANSITION_RESPONSE;

    private static final Transition<Action.Button> BUTTON_TRANSITION = (chat, button) -> TRANSITION_RESPONSE;

    private final AtomicInteger commandResponderCalls = new AtomicInteger();

    private final AtomicInteger buttonResponderCalls = new AtomicInteger();

    private final UnmatchedButtonResponder responder = (state, action) -> {
        buttonResponderCalls.incrementAndGet();
        return Optional.of(CONTEXTUAL_RESPONSE);
    };

    @Test
    void registeredCallbackTransitionShouldWinOverResponder() {
        var machine = machine(responder);
        machine.onCallback(ChatState.ACTIVE, "find", CALLBACK_TRANSITION);

        var chat = chat(ChatState.ACTIVE);
        var result = machine.applyAction(chat, Action.callback("find:next", 1));

        assertThat(result).isEqualTo(TRANSITION_RESPONSE);
        assertThat(buttonResponderCalls).hasValue(0);
    }

    @Test
    void registeredButtonTransitionShouldWinOverResponder() {
        var machine = machine(responder);
        machine.onButton(ChatState.AWAITING_POS, "🏁 Завершить урок", BUTTON_TRANSITION);

        var chat = chat(ChatState.AWAITING_POS);
        var result = machine.applyAction(chat, new Action.Button("🏁 Завершить урок"));

        assertThat(result).isEqualTo(TRANSITION_RESPONSE);
        assertThat(buttonResponderCalls).hasValue(0);
    }

    @Test
    void knownCallbackWithoutTransitionShouldReturnContextualResponseWithoutMutatingChat() {
        var machine = machine(responder);
        machine.onCallback(ChatState.AWAITING_POS, "pos", CALLBACK_TRANSITION);

        var chat = chat(ChatState.STUDENT_DETAILS);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.applyAction(chat, Action.callback("pos:noun", 1));

        assertThat(result).isEqualTo(CONTEXTUAL_RESPONSE);
        assertThat(buttonResponderCalls).hasValue(1);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void knownButtonWithoutTransitionShouldReturnContextualResponseWithoutMutatingChat() {
        var machine = machine(responder);
        machine.onButton(ChatState.ACTIVE, "➕ Новый студент", BUTTON_TRANSITION);

        var chat = chat(ChatState.STUDENT_OPTIONS);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.applyAction(chat, new Action.Button("➕ Новый студент"));

        assertThat(result).isEqualTo(CONTEXTUAL_RESPONSE);
        assertThat(buttonResponderCalls).hasValue(1);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void unknownCallbackAndButtonShouldReturnDefaultWithoutConsultingResponder() {
        var machine = machine(responder);

        var callbackChat = chat(ChatState.STUDENT_OPTIONS);
        var callbackResult = machine.applyAction(callbackChat, Action.callback("bogus", 1));
        assertThat(callbackResult).isSameAs(DEFAULT_RESPONSE);
        assertThat(callbackChat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);

        var buttonChat = chat(ChatState.STUDENT_OPTIONS);
        var buttonResult = machine.applyAction(buttonChat, new Action.Button("кнопка"));
        assertThat(buttonResult).isSameAs(DEFAULT_RESPONSE);
        assertThat(buttonChat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);

        assertThat(buttonResponderCalls).hasValue(0);
    }

    @Test
    void inputShouldNotConsultAnyResponder() {
        var machine = machine(responder);
        machine.onCommand(ChatState.ACTIVE, "/find", (chat, command) -> TRANSITION_RESPONSE);

        var chat = chat(ChatState.STUDENT_OPTIONS);
        var result = machine.applyAction(chat, new Action.Input("x"));

        assertThat(result).isSameAs(DEFAULT_RESPONSE);
        assertThat(buttonResponderCalls).hasValue(0);
        assertThat(commandResponderCalls).hasValue(0);
    }

    @Test
    void emptyResponderResultShouldFallBackToDefault() {
        var machine = machine((state, action) -> Optional.empty());
        machine.onCallback(ChatState.AWAITING_POS, "pos", CALLBACK_TRANSITION);

        var chat = chat(ChatState.STUDENT_DETAILS);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.applyAction(chat, Action.callback("pos:noun", 1));

        assertThat(result).isSameAs(DEFAULT_RESPONSE);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void contextualResponseShouldNotChangeTransitionIntrospection() {
        var machine = machine(responder);
        machine.onCallback(ChatState.ACTIVE, "pos", CALLBACK_TRANSITION);
        machine.onButton(ChatState.ACTIVE, "🏁 Завершить урок", BUTTON_TRANSITION);
        machine.onInput(ChatState.IN_LESSON, (chat, input) -> TRANSITION_RESPONSE);

        var countBefore = machine.transitionCount();
        var readyBefore = machine.isReady();
        var hasCallbackBefore = machine.hasCallback(ChatState.STUDENT_DETAILS, "pos");
        var hasButtonBefore = machine.hasButton(ChatState.STUDENT_OPTIONS, "🏁 Завершить урок");
        var hasInputBefore = machine.hasInput(ChatState.STUDENT_OPTIONS);
        var hasCommandBefore = machine.hasCommand(ChatState.STUDENT_OPTIONS, "/find");

        machine.applyAction(chat(ChatState.STUDENT_DETAILS), Action.callback("pos:noun", 1));
        machine.applyAction(chat(ChatState.STUDENT_OPTIONS), new Action.Button("🏁 Завершить урок"));

        assertThat(countBefore).isEqualTo(3);
        assertThat(machine.transitionCount()).isEqualTo(countBefore);
        assertThat(machine.isReady()).isEqualTo(readyBefore).isTrue();
        assertThat(machine.hasCallback(ChatState.STUDENT_DETAILS, "pos")).isEqualTo(hasCallbackBefore).isFalse();
        assertThat(machine.hasButton(ChatState.STUDENT_OPTIONS, "🏁 Завершить урок")).isEqualTo(hasButtonBefore)
                .isFalse();
        assertThat(machine.hasInput(ChatState.STUDENT_OPTIONS)).isEqualTo(hasInputBefore).isFalse();
        assertThat(machine.hasCommand(ChatState.STUDENT_OPTIONS, "/find")).isEqualTo(hasCommandBefore).isFalse();
    }

    @Test
    void knownTriggersShouldBeDetectedRegardlessOfCurrentState() {
        var machine = machine(responder);
        machine.onCallback(ChatState.ACTIVE, "pos", CALLBACK_TRANSITION);
        machine.onButton(ChatState.ACTIVE, "🏁 Завершить урок", BUTTON_TRANSITION);

        assertThat(machine.isKnownCallback("pos")).isTrue();
        assertThat(machine.isKnownCallback("bogus")).isFalse();
        assertThat(machine.isKnownButton("🏁 Завершить урок")).isTrue();
        assertThat(machine.isKnownButton("x")).isFalse();
    }

    @Test
    void nullConstructorArgumentsShouldFailFast() {
        assertThatThrownBy(() -> new StateMachine(null, (state, command) -> Optional.empty(), responder))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("defaultResponses");
        assertThatThrownBy(() -> new StateMachine(defaults(), null, responder))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("unmatchedCommandResponder");
        assertThatThrownBy(() -> new StateMachine(defaults(), (state, command) -> Optional.empty(), null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("unmatchedButtonResponder");
    }

    @Test
    void renderShouldNotConsultButtonResponder() {
        var machine = machine(responder);
        var chat = chat(ChatState.STUDENT_OPTIONS);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = machine.render(chat);

        assertThat(result).isSameAs(DEFAULT_RESPONSE);
        assertThat(buttonResponderCalls).hasValue(0);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    private StateMachine machine(UnmatchedButtonResponder buttonResponder) {
        return new StateMachine(defaults(), (state, command) -> {
            commandResponderCalls.incrementAndGet();
            return Optional.empty();
        }, buttonResponder);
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
