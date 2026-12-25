package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.LessonStates;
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

    /**
     * Production-стейт-машина тестового контекста для runtime-проверки показанных кнопок
     * (design D9). {@code null} в 5-аргументном конструкторе — проверка не выполняется
     * (unit-тесты захвата исходящих вызовов).
     */
    private final StateMachine stateMachine;

    /**
     * Отключает автоматическую проверку инварианта «не более одного активного inline-меню» —
     * только для сценариев отказа удаления сообщения (test-plan TP-54, TP-61…TP-63).
     */
    private boolean allowStaleInlineMenus;

    public BotTester(EnglishTutorBot bot, ResponseSender responseSender, BotDbInspector db, Long chatId,
            OutgoingCallsRecorder recorder) {
        this(bot, responseSender, db, chatId, recorder, null);
    }

    public BotTester(EnglishTutorBot bot, ResponseSender responseSender, BotDbInspector db, Long chatId,
            OutgoingCallsRecorder recorder, StateMachine stateMachine) {
        this.bot = bot;
        this.chatId = chatId;
        this.db = db;
        this.recorder = recorder;
        this.stateMachine = stateMachine;
    }

    public void receive(Update update) {
        bot.onUpdateReceived(update);
        verifySingleInlineMenuInvariant();
        verifyShownButtonsHaveHandlers();
    }

    /**
     * Явно отключает проверку инварианта одного inline-меню для этого чата (сценарии отказа
     * удаления, когда старое сообщение остаётся кликабельным).
     */
    public void allowStaleInlineMenus() {
        allowStaleInlineMenus = true;
    }

    /**
     * Id текущего активного inline-меню чата по модели истории ({@code null}, если меню нет).
     */
    public Integer liveInlineMenuId() {
        return recorder.liveInlineMenuId(chatId);
    }

    public List<Integer> liveInlineMenuIds() {
        return recorder.liveInlineMenuIds(chatId);
    }

    /**
     * Модель видимой reply-клавиатуры чата: {@code true}, если последняя reply-клавиатура не
     * снята служебным {@code ReplyKeyboardRemove}.
     */
    public boolean replyKeyboardVisible() {
        return recorder.replyKeyboard(chatId).isPresent();
    }

    /**
     * Тексты кнопок видимой reply-клавиатуры чата (пустой список, если не видима).
     */
    public List<String> replyKeyboardButtons() {
        return recorder.replyKeyboard(chatId).orElse(List.of());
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
        var liveMenuId = liveInlineMenuId();
        callback(liveMenuId != null ? liveMenuId : lastMessageId(), data);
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

    /**
     * Отправленные обучающие ролики (issue #113): {@code file_id} и подпись.
     */
    public List<BotCall.SentVideo> videos() {
        return recorder.videos();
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

    private void verifySingleInlineMenuInvariant() {
        if (allowStaleInlineMenus) {
            return;
        }
        var liveMenuIds = recorder.liveInlineMenuIds(chatId);
        if (liveMenuIds.size() > 1) {
            throw new AssertionError("Active inline menu invariant violated for chat " + chatId
                    + ": live inline menus " + liveMenuIds);
        }
    }

    /**
     * Runtime-проверка показанных кнопок после апдейта (issue #151, design D9): каждая inline-кнопка
     * активного inline-меню имеет callback-переход по префиксу в фактическом состоянии чата,
     * каждая кнопка видимой reply-клавиатуры — button-переход, а reply-клавиатура допустима только
     * в пяти состояниях урока.
     *
     * <p>Если после апдейта строки {@code chat} ещё нет (не-текстовый апдейт до регистрации),
     * проверка для этого апдейта пропускается без ошибки — у чата нет состояния (G4 F5). Другие
     * ошибки чтения БД и неизвестные значения состояния не подавляются.</p>
     */
    private void verifyShownButtonsHaveHandlers() {
        if (allowStaleInlineMenus || stateMachine == null) {
            return;
        }
        var rawState = db.chatStateOrNull(chatId);
        if (rawState == null) {
            return;
        }
        var state = ChatState.valueOf(rawState);

        var liveMenuId = recorder.liveInlineMenuId(chatId);
        if (liveMenuId != null) {
            var buttons = recorder.liveInlineMenuButtons(chatId).getOrDefault(liveMenuId, List.of());
            for (var button : buttons) {
                var prefix = CallbackData.parse(button.callbackData()).prefix();
                if (!stateMachine.hasCallback(state, prefix)) {
                    throw new AssertionError("Shown button without handler: state=" + state + ", button="
                            + prefix);
                }
            }
        }

        recorder.replyKeyboard(chatId).ifPresent(replyButtons -> {
            if (!LessonStates.contains(state)) {
                var button = replyButtons.isEmpty() ? "<reply-keyboard>" : replyButtons.get(0);
                throw new AssertionError("Shown button without handler: state=" + state + ", button=" + button);
            }
            for (var text : replyButtons) {
                if (!stateMachine.hasButton(state, text)) {
                    throw new AssertionError("Shown button without handler: state=" + state + ", button="
                            + text);
                }
            }
        });
    }
}
