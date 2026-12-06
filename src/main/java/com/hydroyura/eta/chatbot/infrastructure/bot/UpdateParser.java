package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.view.Buttons;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.List;
import java.util.Optional;

import static java.lang.Boolean.FALSE;

@RequiredArgsConstructor
@Slf4j
@Component
public final class UpdateParser {

    public Optional<Action> parseUpdate(Update update) {

        // check if callBack
        if (update.hasCallbackQuery()) {
            var callbackQuery = update.getCallbackQuery();
            if (callbackQuery.getMessage() == null) {
                return Optional.empty();
            }
            var data = callbackQuery.getData();
            if (data == null) {
                return Optional.empty();
            }
            var messageId = callbackQuery.getMessage().getMessageId();
            // Единственная точка разбора callback-данных: "student:<uuid>" -> prefix="student", payload="<uuid>"
            return Optional.of(new Action.Callback(CallbackData.parse(data), messageId));
        }

        // check if command or input param
        if (update.hasMessage()) {
            var text = update.getMessage().getText();

            // non-text messages (stickers, voice, photo, caption-only photo) have no text;
            // guard must run before command/reply-button detection to avoid Set.contains(null) NPE
            if (text == null) {
                return Optional.empty();
            }

            var isCommand = Optional.ofNullable(update.getMessage().getEntities())
                    .stream()
                    .flatMap(List::stream)
                    .findFirst()
                    .map(MessageEntity::getType)
                    .map("BOT_COMMAND"::equalsIgnoreCase)
                    .orElse(FALSE);

            if (isCommand) {
                return Optional.of(new Action.Command(text));
            }

            if (Buttons.getReplyButtons().contains(text)) {
                return Optional.of(new Action.Button(text));
            }

            return Optional.of(new Action.Input(text));
        }

        throw new RuntimeException("Can't parse Update object");
    }

}
