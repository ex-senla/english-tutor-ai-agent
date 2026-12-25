package com.hydroyura.eta.chatbot.view.support;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.shared.api.Glyphs;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;

import java.util.List;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class SupportView {

    private SupportView() {
    }

    public static ActionResult thread(SupportThreadHistory history) {
        return new ActionResult.TextWithInlineKeyboard(history(history, Messages.SUPPORT_ENTER),
                backKeyboard());
    }

    public static ActionResult sent(SupportThreadHistory history) {
        return new ActionResult.TextWithInlineKeyboard(history(history, Messages.SUPPORT_SENT),
                backKeyboard());
    }

    private static String history(SupportThreadHistory history, String header) {
        var builder = new StringBuilder(header);
        if (history.truncated()) {
            builder.append("\n\n").append(Messages.SUPPORT_HISTORY_TRUNCATED.formatted(history.messages().size()));
        }
        var messages = history.messages();
        if (messages.isEmpty()) {
            builder.append("\n\nИстория пуста.");
        } else {
            messages.forEach(message -> builder.append("\n\n")
                    .append(message.author() == SupportAuthor.TEACHER ? Glyphs.TEACHER + " Вы"
                            : Glyphs.ADMIN + " Поддержка")
                    .append(": ")
                    .append(message.text()));
        }
        return builder.toString();
    }

    private static List<List<ActionResult.InlineButton>> backKeyboard() {
        return List.of(List.of(new ActionResult.InlineButton(Glyphs.BACK + " Назад",
                createCallbackData(Callbacks.SUPPORT, Callbacks.BACK))));
    }
}
