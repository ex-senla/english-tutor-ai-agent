package com.hydroyura.eta.chatbot.domain.action;

public sealed interface Action permits Action.Command, Action.Input, Action.Callback, Action.Button {

    record Command(String command) implements Action {
    }

    record Input(String text) implements Action {
    }

    record Callback(CallbackData data, int messageId) implements Action {

        public String prefix() {
            return data.prefix();
        }

        public String payload() {
            return data.payload();
        }
    }

    record Button(String command) implements Action {
    }

    /**
     * Фабрика callback-действия из сырой строки wire-формата {@code prefix:part[:part…]}.
     * Проходит через единственный парсер {@link CallbackData#parse(String)}.
     */
    static Callback callback(String raw, int messageId) {
        return new Callback(CallbackData.parse(raw), messageId);
    }
}
