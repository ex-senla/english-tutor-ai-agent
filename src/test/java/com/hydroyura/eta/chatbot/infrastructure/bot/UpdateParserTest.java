package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.view.Buttons;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UpdateParserTest {

    private static final Long CHAT_ID = 777L;

    private final UpdateParser parser = new UpdateParser();

    @Test
    void shouldParsePlainTextAsInput() {
        var update = textUpdate("hello");

        assertThat(parser.parseUpdate(update)).contains(new Action.Input("hello"));
    }

    @Test
    void shouldParseReplyButtonAsButton() {
        var update = textUpdate(Buttons.FINISH_LESSON);

        assertThat(parser.parseUpdate(update)).contains(new Action.Button(Buttons.FINISH_LESSON));
    }

    @Test
    void shouldParseAdminPanelReplyButtonAsButton() {
        assertThat(parser.parseUpdate(textUpdate(Buttons.ADMIN_PANEL)))
                .contains(new Action.Button(Buttons.ADMIN_PANEL));
    }

    @Test
    void shouldParsePreviousStyleLabelsAsInput() {
        assertThat(parser.parseUpdate(textUpdate("◀ Back"))).contains(new Action.Input("◀ Back"));
        assertThat(parser.parseUpdate(textUpdate("▶ Start Lesson")))
                .contains(new Action.Input("▶ Start Lesson"));
    }

    @Test
    void shouldParseCommandAsCommand() {
        var update = commandUpdate("/register");

        assertThat(parser.parseUpdate(update)).contains(new Action.Command("/register"));
    }

    @Test
    void shouldParseValidCallback() {
        var update = callbackUpdate("student:123", 42);

        assertThat(parser.parseUpdate(update)).contains(Action.callback("student" + ":" + "123", 42));
    }

    @Test
    void shouldReturnEmptyOnNullTextMessage() {
        var update = textUpdate(null);

        assertThat(parser.parseUpdate(update)).isEmpty();
    }

    @Test
    void shouldReturnEmptyOnCaptionOnlyPhoto() {
        var message = new Message();
        message.setChat(chat(CHAT_ID));
        message.setCaption("a photo caption");
        message.setText(null);

        var update = new Update();
        update.setMessage(message);

        assertThat(parser.parseUpdate(update)).isEmpty();
    }

    @Test
    void shouldReturnEmptyOnCallbackWithoutMessage() {
        var callbackQuery = new CallbackQuery();
        callbackQuery.setData("student:123");

        var update = new Update();
        update.setCallbackQuery(callbackQuery);

        assertThat(parser.parseUpdate(update)).isEmpty();
    }

    @Test
    void shouldReturnEmptyOnCallbackWithoutMessageEvenWithData() {
        var callbackQuery = new CallbackQuery();
        callbackQuery.setData("action:startlesson");

        var update = new Update();
        update.setCallbackQuery(callbackQuery);

        assertThat(parser.parseUpdate(update)).isEmpty();
    }

    @Test
    void shouldThrowOnUnknownUpdateForm() {
        var update = new Update();
        update.setEditedMessage(new Message());

        assertThatThrownBy(() -> parser.parseUpdate(update))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Can't parse Update object");
    }

    private static Update textUpdate(String text) {
        return update(message(CHAT_ID, text, List.of()));
    }

    private static Update commandUpdate(String command) {
        var entity = new MessageEntity();
        entity.setType("bot_command");
        entity.setOffset(0);
        entity.setLength(command.length());
        return update(message(CHAT_ID, command, List.of(entity)));
    }

    private static Update callbackUpdate(String data, int messageId) {
        var message = new Message();
        message.setMessageId(messageId);
        message.setChat(chat(CHAT_ID));

        var callbackQuery = new CallbackQuery();
        callbackQuery.setData(data);
        callbackQuery.setMessage(message);

        var update = new Update();
        update.setCallbackQuery(callbackQuery);
        return update;
    }

    private static Update update(Message message) {
        var update = new Update();
        update.setMessage(message);
        return update;
    }

    private static Message message(Long chatId, String text, List<MessageEntity> entities) {
        var message = new Message();
        message.setChat(chat(chatId));
        message.setText(text);
        if (!entities.isEmpty()) {
            message.setEntities(entities);
        }
        return message;
    }

    private static Chat chat(Long chatId) {
        var chat = new Chat();
        chat.setId(chatId);
        return chat;
    }
}
