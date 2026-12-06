package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;

/**
 * Единый механизм диспатча под-действий композитного callback-перехода.
 *
 * <p>Первичный диспатч по префиксу остаётся в {@code StateMachine} ({@code TransitionKey(state, prefix)});
 * здесь же сопоставляются части payload одного префикса. Поддерживаются два вида сопоставления:</p>
 * <ul>
 * <li>{@code exact(tokens…)} — точное совпадение всей последовательности payload-частей
 * (лишние части не совпадают);</li>
 * <li>{@code subAction(token)} — совпадение под-действия (первой payload-части) при наличии
 * хотя бы одного дополнительного аргумента (сохраняет семантику {@code startsWith(token + ":")}).</li>
 * </ul>
 *
 * <p>Сопоставление идёт по порядку объявления регистраций. Для несовпавшего payload возвращается
 * запасной ответ — по умолчанию {@code USE_BUTTONS_BELOW}; композитный переход может задать свой.</p>
 */
public final class CallbackDispatcher {

    @FunctionalInterface
    public interface CallbackHandler {

        ActionResult handle(Chat chat, Action.Callback callback);
    }

    private record Registration(String[] tokens, boolean subAction, CallbackHandler handler) {

        Registration {
            Objects.requireNonNull(tokens, "tokens");
            Objects.requireNonNull(handler, "handler");
        }

        boolean matches(CallbackData data) {
            var all = data.parts();
            if (subAction) {
                return all.size() >= 3 && tokens[0].equals(all.get(1));
            }
            var payloadCount = all.size() - 1;
            if (payloadCount != tokens.length) {
                return false;
            }
            for (var i = 0; i < tokens.length; i++) {
                if (!tokens[i].equals(all.get(i + 1))) {
                    return false;
                }
            }
            return true;
        }
    }

    private final List<Registration> registrations;

    private final CallbackHandler otherwise;

    private CallbackDispatcher(List<Registration> registrations, CallbackHandler otherwise) {
        this.registrations = List.copyOf(registrations);
        this.otherwise = otherwise;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static CallbackHandler fromTransition(Transition<Action.Callback> transition) {
        Objects.requireNonNull(transition, "transition");
        return (chat, callback) -> transition.transit(chat, callback);
    }

    public ActionResult dispatch(Chat chat, Action.Callback callback) {
        for (var registration : registrations) {
            if (registration.matches(callback.data())) {
                return registration.handler().handle(chat, callback);
            }
        }
        return otherwise.handle(chat, callback);
    }

    public static final class Builder {

        private final List<Registration> registrations = new ArrayList<>();

        private CallbackHandler otherwise = (chat, callback) -> new ActionResult.TextResponse(USE_BUTTONS_BELOW);

        public Builder exact(String token, CallbackHandler handler) {
            return register(new Registration(new String[]{token}, false, handler));
        }

        public Builder exact(String first, String second, CallbackHandler handler) {
            return register(new Registration(new String[]{first,
                    second}, false, handler));
        }

        public Builder subAction(String token, CallbackHandler handler) {
            return register(new Registration(new String[]{token}, true, handler));
        }

        public Builder otherwise(CallbackHandler handler) {
            this.otherwise = Objects.requireNonNull(handler, "handler");
            return this;
        }

        public Builder otherwise(ActionResult result) {
            Objects.requireNonNull(result, "result");
            this.otherwise = (chat, callback) -> result;
            return this;
        }

        public CallbackDispatcher build() {
            return new CallbackDispatcher(registrations, otherwise);
        }

        private Builder register(Registration registration) {
            registrations.add(registration);
            return this;
        }
    }
}
