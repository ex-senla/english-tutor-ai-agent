package com.hydroyura.eta.chatbot.application.statemachine;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedButtonResponder;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedCommandResponder;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.TransitionKey;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class StateMachine {

    private final Map<TransitionKey, Transition<? super Action.Command>> commandTransitions = new HashMap<>();

    private final Map<ChatState, Transition<? super Action.Input>> inputTransitions = new EnumMap<>(ChatState.class);

    private final Map<TransitionKey, Transition<? super Action.Callback>> callbackTransitions = new HashMap<>();

    private final Map<TransitionKey, Transition<? super Action.Button>> buttonTransitions = new HashMap<>();

    private final Map<ChatState, ActionResult> defaultResponses;

    private final UnmatchedCommandResponder unmatchedCommandResponder;

    private final UnmatchedButtonResponder unmatchedButtonResponder;

    public StateMachine(Map<ChatState, ActionResult> defaultResponses,
            UnmatchedCommandResponder unmatchedCommandResponder,
            UnmatchedButtonResponder unmatchedButtonResponder) {
        this.defaultResponses = Objects.requireNonNull(defaultResponses, "defaultResponses must not be null");
        this.unmatchedCommandResponder = Objects.requireNonNull(unmatchedCommandResponder,
                "unmatchedCommandResponder must not be null");
        this.unmatchedButtonResponder = Objects.requireNonNull(unmatchedButtonResponder,
                "unmatchedButtonResponder must not be null");
    }

    public void onCommand(ChatState initialState, String command, Transition<? super Action.Command> transition) {
        commandTransitions.put(new TransitionKey(initialState, command), transition);
    }

    public void onInput(ChatState initialState, Transition<? super Action.Input> transition) {
        inputTransitions.put(initialState, transition);
    }

    public void onCallback(ChatState initialState, String command, Transition<? super Action.Callback> transition) {
        callbackTransitions.put(new TransitionKey(initialState, command), transition);
    }

    public void onButton(ChatState initialState, String command, Transition<? super Action.Button> transition) {
        buttonTransitions.put(new TransitionKey(initialState, command), transition);
    }

    public ActionResult render(Chat chat) {
        return defaultResponses.get(chat.getState());
    }

    public ActionResult applyAction(Chat chat, Action action) {
        return switch (action) {
            case Action.Command command -> applyCommand(chat, command);
            case Action.Input input -> apply(chat, inputTransitions.get(chat.getState()), input);
            case Action.Callback callback -> applyButtonLike(chat,
                    callbackTransitions.get(new TransitionKey(chat.getState(), callback.prefix())), callback,
                    isKnownCallback(callback.prefix()));
            case Action.Button button -> applyButtonLike(chat,
                    buttonTransitions.get(new TransitionKey(chat.getState(), button.command())), button,
                    isKnownButton(button.command()));
        };
    }

    /**
     * Ветка команды: зарегистрированный переход важнее фолбэка (R8 #129). Если перехода нет,
     * сначала запрашивается контекстный ответ на команду меню, и только при его отсутствии
     * возвращается default-ответ состояния. Контекстный ответ — отдельный слой и в число
     * переходов не попадает.
     */
    private ActionResult applyCommand(Chat chat, Action.Command command) {
        var transition = commandTransitions.get(new TransitionKey(chat.getState(), command.command()));
        if (Objects.nonNull(transition)) {
            return transition.transit(chat, command);
        }

        return unmatchedCommandResponder.respond(chat.getState(), command)
                .orElseGet(() -> defaultResponses.get(chat.getState()));
    }

    private <T extends Action> ActionResult apply(Chat chat, Transition<? super T> transition, T action) {
        if (transition == null) {
            return defaultResponses.get(chat.getState());
        }

        return transition.transit(chat, action);
    }

    /**
     * Ветка кнопки/callback (issue #151): зарегистрированный переход важнее контекстного ответа.
     * Если перехода нет и триггер известен машине по регистрации в другом состоянии, сначала
     * запрашивается контекстный ответ на неактуальную кнопку, и только при его отсутствии
     * возвращается default-ответ состояния. Контекстный ответ — отдельный слой и в число
     * переходов не попадает.
     */
    private <T extends Action> ActionResult applyButtonLike(Chat chat, Transition<? super T> transition, T action,
            boolean known) {
        if (Objects.nonNull(transition)) {
            return transition.transit(chat, action);
        }
        if (known) {
            return unmatchedButtonResponder.respond(chat.getState(), action)
                    .orElseGet(() -> defaultResponses.get(chat.getState()));
        }
        return defaultResponses.get(chat.getState());
    }

    //TODO переделать проверку
    public boolean isReady() {
        return !inputTransitions.containsValue(null);
    }

    public boolean hasCommand(ChatState state, String command) {
        return commandTransitions.containsKey(new TransitionKey(state, command));
    }

    public boolean hasCallback(ChatState state, String callback) {
        return callbackTransitions.containsKey(new TransitionKey(state, callback));
    }

    public boolean hasButton(ChatState state, String button) {
        return buttonTransitions.containsKey(new TransitionKey(state, button));
    }

    public boolean hasInput(ChatState state) {
        return inputTransitions.containsKey(state);
    }

    /**
     * Известен ли машине callback-префикс по регистрации хотя бы в одном состоянии.
     */
    public boolean isKnownCallback(String prefix) {
        return callbackTransitions.keySet().stream()
                .anyMatch(key -> Objects.equals(key.trigger(), prefix));
    }

    /**
     * Известна ли машине reply-кнопка по тексту по регистрации хотя бы в одном состоянии.
     */
    public boolean isKnownButton(String text) {
        return buttonTransitions.keySet().stream()
                .anyMatch(key -> Objects.equals(key.trigger(), text));
    }

    public int transitionCount() {
        return commandTransitions.size()
                + inputTransitions.size()
                + callbackTransitions.size()
                + buttonTransitions.size();
    }

}
