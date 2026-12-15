package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.infrastructure.bot.ResponseSender;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Инфраструктурные проверки E2E-модели истории чата и {@link BotTester} (test-plan TP-72,
 * дельта {@code e2e-bot-testing}): инвариант одного inline-меню, редактирование/удаление,
 * отключение проверки, адресация callback и сохранение счётчика при {@code reset()}.
 */
class OutgoingCallsRecorderTest {

    private static final Long CHAT_ID = 777L;

    @Test
    void invariantViolationShouldThrowAssertionErrorWithIds() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(message(CHAT_ID, "Меню 1", true));
        sender.send(message(CHAT_ID, "Меню 2", true));

        var tester = new BotTester(mock(EnglishTutorBot.class), sender, null, CHAT_ID, recorder);

        assertThatThrownBy(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi")))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("1")
                .hasMessageContaining("2");
    }

    @Test
    void allowStaleInlineMenusShouldDisableInvariantCheck() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(message(CHAT_ID, "Меню 1", true));
        sender.send(message(CHAT_ID, "Меню 2", true));

        var bot = mock(EnglishTutorBot.class);
        var tester = new BotTester(bot, sender, null, CHAT_ID, recorder);
        tester.allowStaleInlineMenus();

        assertThatCode(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi"))).doesNotThrowAnyException();
        assertThat(tester.liveInlineMenuIds()).containsExactly(1, 2);
    }

    @Test
    void editWithoutButtonsAndDeleteShouldRemoveMessageFromModel() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);

        sender.send(message(CHAT_ID, "Меню", true));
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).containsExactly(1);

        sender.edit(edit(CHAT_ID, 1, List.of()));
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).isEmpty();

        sender.send(message(CHAT_ID, "Меню 2", true));
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).containsExactly(2);

        sender.delete(delete(CHAT_ID, 2));
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).isEmpty();

        sender.edit(edit(CHAT_ID, 9, List.of(List.of(
                InlineKeyboardButton.builder().text("btn").callbackData("cb").build()))));
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).containsExactly(9);
    }

    @Test
    void doThrowOnDeleteShouldKeepMessageInModelAndAllowClickingIt() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(message(CHAT_ID, "Меню", true));

        doThrow(new TelegramApiException("not found")).when(sender).delete(argThat(
                (DeleteMessage delete) -> delete.getMessageId() == 1));

        assertThatThrownBy(() -> sender.delete(delete(CHAT_ID, 1)))
                .isInstanceOf(TelegramApiException.class);
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).containsExactly(1);

        var bot = mock(EnglishTutorBot.class);
        var tester = new BotTester(bot, sender, null, CHAT_ID, recorder);
        tester.allowStaleInlineMenus();
        tester.callback(1, "exreview:approve");

        var captor = ArgumentCaptor.forClass(Update.class);
        verify(bot).onUpdateReceived(captor.capture());
        assertThat(captor.getValue().getCallbackQuery().getMessage().getMessageId()).isEqualTo(1);
    }

    @Test
    void callbackWithoutMessageIdShouldAddressLiveMenuInsteadOfLastInformationalMessage() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(message(CHAT_ID, "Меню", true));
        sender.send(message(CHAT_ID, "Используйте кнопки ниже", false));

        var bot = mock(EnglishTutorBot.class);
        var tester = new BotTester(bot, sender, null, CHAT_ID, recorder);
        tester.callback("student:123");

        var captor = ArgumentCaptor.forClass(Update.class);
        verify(bot).onUpdateReceived(captor.capture());
        assertThat(captor.getValue().getCallbackQuery().getMessage().getMessageId()).isEqualTo(1);
    }

    @Test
    void resetShouldKeepCounterModelAndLastMessageId() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);

        sender.send(message(CHAT_ID, "Меню", true));
        assertThat(recorder.lastMessageId()).isEqualTo(1);

        recorder.reset();

        assertThat(recorder.calls()).isEmpty();
        assertThat(recorder.lastMessageId()).isEqualTo(1);
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).containsExactly(1);

        sender.send(message(CHAT_ID, "Меню 2", true));
        assertThat(recorder.lastMessageId()).isGreaterThan(1);
        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).containsExactly(1, recorder.lastMessageId());
    }

    @Test
    void callbackFallbackAfterResetShouldUsePreservedLastMessageId() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(message(CHAT_ID, "Меню", true));
        sender.edit(edit(CHAT_ID, 1, List.of()));
        sender.send(message(CHAT_ID, "Информационное", false));
        int lastMessageId = recorder.lastMessageId();
        recorder.reset();

        var bot = mock(EnglishTutorBot.class);
        var tester = new BotTester(bot, sender, null, CHAT_ID, recorder);
        tester.callback("action:details");

        var captor = ArgumentCaptor.forClass(Update.class);
        verify(bot).onUpdateReceived(captor.capture());
        assertThat(captor.getValue().getCallbackQuery().getMessage().getMessageId()).isEqualTo(lastMessageId);
    }

    @Test
    void historyModelShouldBeMaintainedPerChat() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(message(CHAT_ID, "Меню 1", true));
        sender.send(message(888L, "Меню 2", true));

        sender.delete(delete(CHAT_ID, 1));

        assertThat(recorder.liveInlineMenuIds(CHAT_ID)).isEmpty();
        assertThat(recorder.liveInlineMenuIds(888L)).containsExactly(2);
    }

    @Test
    void liveInlineMenuButtonsShouldTrackSendEditDeleteAndReset() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);

        sender.send(message(CHAT_ID, "Меню", true));
        assertThat(recorder.liveInlineMenuButtons(CHAT_ID).get(1))
                .extracting(BotButton::callbackData).containsExactly("cb");

        sender.edit(edit(CHAT_ID, 1, List.of(List.of(
                InlineKeyboardButton.builder().text("btn2").callbackData("cb2").build()))));
        assertThat(recorder.liveInlineMenuButtons(CHAT_ID).get(1))
                .extracting(BotButton::callbackData).containsExactly("cb2");

        recorder.reset();
        assertThat(recorder.liveInlineMenuButtons(CHAT_ID).get(1))
                .extracting(BotButton::callbackData).containsExactly("cb2");

        sender.edit(edit(CHAT_ID, 1, List.of()));
        assertThat(recorder.liveInlineMenuButtons(CHAT_ID)).isEmpty();

        sender.send(message(CHAT_ID, "Меню 2", true));
        sender.delete(delete(CHAT_ID, recorder.lastMessageId()));
        assertThat(recorder.liveInlineMenuButtons(CHAT_ID)).isEmpty();
    }

    @Test
    void replyKeyboardModelShouldTrackMarkupAndRemoveAndSurviveReset() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);

        assertThat(recorder.replyKeyboard(CHAT_ID)).isEmpty();

        sender.send(replyMessage(CHAT_ID, "Урок", "🏁 Завершить урок"));
        assertThat(recorder.replyKeyboard(CHAT_ID)).contains(List.of("🏁 Завершить урок"));

        sender.send(removeKeyboardMessage(CHAT_ID));
        assertThat(recorder.replyKeyboard(CHAT_ID)).isEmpty();

        sender.send(replyMessage(CHAT_ID, "Урок", "🏁 Завершить урок"));
        recorder.reset();
        assertThat(recorder.replyKeyboard(CHAT_ID)).contains(List.of("🏁 Завершить урок"));

        sender.send(message(CHAT_ID, "Текст", false));
        sender.edit(edit(CHAT_ID, 9, List.of()));
        sender.delete(delete(CHAT_ID, 9));
        assertThat(recorder.replyKeyboard(CHAT_ID)).contains(List.of("🏁 Завершить урок"));
    }

    @Test
    void replyKeyboardRemoveShouldStayKeyboardKindNoneAndBePerChat() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);

        sender.send(replyMessage(CHAT_ID, "Урок", "🏁 Завершить урок"));
        sender.send(replyMessage(888L, "Урок", "🏁 Завершить урок"));
        sender.send(removeKeyboardMessage(CHAT_ID));

        assertThat(recorder.replyKeyboard(CHAT_ID)).isEmpty();
        assertThat(recorder.replyKeyboard(888L)).contains(List.of("🏁 Завершить урок"));

        var removal = recorder.messages().get(2);
        assertThat(removal.text()).isEqualTo("...");
        assertThat(removal.keyboard()).isEqualTo(KeyboardKind.NONE);
    }

    private static SendMessage message(Long chatId, String text, boolean inline) {
        var builder = SendMessage.builder().chatId(chatId.toString()).text(text);
        if (inline) {
            builder.replyMarkup(new InlineKeyboardMarkup(List.of(List.of(
                    InlineKeyboardButton.builder().text("btn").callbackData("cb").build()))));
        }
        return builder.build();
    }

    private static SendMessage replyMessage(Long chatId, String text, String buttonLabel) {
        var row = new KeyboardRow();
        row.add(KeyboardButton.builder().text(buttonLabel).build());
        return SendMessage.builder()
                .chatId(chatId.toString())
                .text(text)
                .replyMarkup(ReplyKeyboardMarkup.builder().keyboard(List.of(row)).build())
                .build();
    }

    private static SendMessage removeKeyboardMessage(Long chatId) {
        return SendMessage.builder()
                .chatId(chatId.toString())
                .text("...")
                .replyMarkup(ReplyKeyboardRemove.builder().removeKeyboard(true).build())
                .build();
    }

    private static EditMessageText edit(Long chatId, int messageId, List<List<InlineKeyboardButton>> keyboard) {
        return EditMessageText.builder()
                .chatId(chatId.toString())
                .messageId(messageId)
                .text("edited")
                .replyMarkup(new InlineKeyboardMarkup(keyboard))
                .build();
    }

    private static DeleteMessage delete(Long chatId, int messageId) {
        return DeleteMessage.builder().chatId(chatId.toString()).messageId(messageId).build();
    }
}
