package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.infrastructure.bot.ResponseSender;
import java.util.List;
import java.util.Map;
import org.telegram.telegrambots.meta.api.objects.Update;

/**
 * Фасад E2E-прогона конвейера бота, привязанный к {@code chatId} теста: приём
 * {@link Update}, удобные фабрики команд/текста/кнопок/коллбэков, доступ к перехваченным
 * исходящим вызовам и персистентному состоянию.
 */
public final class BotTester {

    /**
     * Текст служебного сообщения скрытия reply-клавиатуры (см. {@code EnglishTutorBot#removeReplyKeyboard}).
     */
    private static final String REPLY_KEYBOARD_REMOVE_TEXT = "...";

    private final EnglishTutorBot bot;

    private final Long chatId;

    private final OutgoingCallsRecorder recorder;

    private final BotDbInspector db;

    public BotTester(EnglishTutorBot bot, ResponseSender responseSender, BotDbInspector db, Long chatId,
            OutgoingCallsRecorder recorder) {
        this.bot = bot;
        this.chatId = chatId;
        this.db = db;
        this.recorder = recorder;
    }

    public void receive(Update update) {
        bot.onUpdateReceived(update);
    }

    public void command(String command) {
        receive(TestUpdates.command(chatId, command));
    }

    public void text(String text) {
        receive(TestUpdates.text(chatId, text));
    }

    public void button(String buttonText) {
        receive(TestUpdates.button(chatId, buttonText));
    }

    public void callback(String data) {
        callback(lastMessageId(), data);
    }

    public void callback(int messageId, String data) {
        receive(TestUpdates.callback(chatId, messageId, data));
    }

    /**
     * Отправляет не-текстовый апдейт (стикер/войс/фото) через реальный {@code onUpdateReceived}.
     */
    public void sticker() {
        receive(TestUpdates.nonText(chatId));
    }

    public int lastMessageId() {
        return recorder.lastMessageId();
    }

    public List<BotCall> calls() {
        return recorder.calls();
    }

    public List<BotCall.SentMessage> messages() {
        return recorder.messages();
    }

    /**
     * Отправленные сообщения без служебной пары скрытия reply-клавиатуры.
     */
    public List<BotCall.SentMessage> messagesExcludingReplyKeyboardRemoval() {
        return recorder.messages().stream()
                .filter(message -> !REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))
                .toList();
    }

    public List<BotCall.SentDocument> documents() {
        return recorder.documents();
    }

    public List<BotCall.EditedMessage> edits() {
        return recorder.edits();
    }

    public List<BotCall.DeletedMessage> deletes() {
        return recorder.deletes();
    }

    public BotCall.SentMessage lastMessage() {
        return recorder.lastMessage();
    }

    public String chatState() {
        return db.chatState(chatId);
    }

    public Map<String, Object> chatContext() {
        return db.chatContext(chatId);
    }

    public Map<String, Object> chatContextDecoded() {
        return db.chatContextDecoded(chatId);
    }

    public List<Map<String, Object>> rows(String table) {
        return db.rows(table);
    }

    public int count(String table) {
        return db.count(table);
    }

    public void reset() {
        recorder.reset();
    }
}
