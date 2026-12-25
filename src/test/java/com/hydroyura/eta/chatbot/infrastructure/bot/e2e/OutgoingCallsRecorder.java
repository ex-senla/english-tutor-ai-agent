package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.infrastructure.bot.ResponseSender;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;

import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/**
 * Перехватывает все вызовы мока {@link ResponseSender} и складывает их в общий список
 * в порядке вызова. {@code send(SendMessage)} возвращает синтетический {@link Message}
 * с монотонно растущим {@code messageId}.
 */
public final class OutgoingCallsRecorder {

    private final List<BotCall> calls = new ArrayList<>();

    /**
     * Модель истории чата: для каждого {@code chatId} — упорядоченное множество id сообщений,
     * которые сейчас несут непустую inline-клавиатуру (порядок: последнее добавленное — самое
     * актуальное меню).
     */
    private final Map<Long, LinkedHashSet<Integer>> liveInlineMenus = new HashMap<>();

    /**
     * Текущие inline-кнопки каждого живого inline-меню: для каждого {@code chatId} — карта
     * {@code messageId → кнопки}. Обновляется на send/edit, очищается на delete или edit без
     * кнопок (design D9).
     */
    private final Map<Long, Map<Integer, List<BotButton>>> liveInlineMenuButtons = new HashMap<>();

    /**
     * Модель видимой reply-клавиатуры: для каждого {@code chatId} — тексты кнопок текущей
     * видимой reply-клавиатуры. Отсутствие записи — клавиатура не видима. {@code ReplyKeyboardRemove}
     * убирает запись; остальные вызовы модель не меняют (design D9).
     */
    private final Map<Long, List<String>> replyKeyboards = new HashMap<>();

    private int nextMessageId = 1;

    private int lastMessageId = 0;

    public void install(ResponseSender mock) throws TelegramApiException {
        doAnswer(invocation -> {
            var message = invocation.getArgument(0, SendMessage.class);
            var id = nextMessageId++;
            lastMessageId = id;
            calls.add(toSentMessage(id, message));
            var chatId = Long.valueOf(message.getChatId());
            if (message.getReplyMarkup() instanceof InlineKeyboardMarkup markup && hasButtons(markup)) {
                liveMenus(chatId).add(id);
                liveInlineMenuButtons.computeIfAbsent(chatId, ignored -> new LinkedHashMap<>())
                        .put(id, inlineButtons(markup));
            }
            if (message.getReplyMarkup() instanceof ReplyKeyboardMarkup replyMarkup) {
                replyKeyboards.put(chatId, replyButtons(replyMarkup));
            }
            if (message.getReplyMarkup() instanceof ReplyKeyboardRemove) {
                replyKeyboards.remove(chatId);
            }
            return syntheticMessage(id);
        }).when(mock).send(any(SendMessage.class));

        doAnswer(invocation -> {
            var document = invocation.getArgument(0, SendDocument.class);
            calls.add(toSentDocument(document));
            return null;
        }).when(mock).send(any(SendDocument.class));

        doAnswer(invocation -> {
            var video = invocation.getArgument(0, SendVideo.class);
            calls.add(toSentVideo(video));
            return null;
        }).when(mock).send(any(SendVideo.class));

        doAnswer(invocation -> {
            var edit = invocation.getArgument(0, EditMessageText.class);
            calls.add(toEditedMessage(edit));
            var chatId = Long.valueOf(edit.getChatId());
            var menus = liveMenus(chatId);
            var menuButtons = liveInlineMenuButtons.computeIfAbsent(chatId, ignored -> new LinkedHashMap<>());
            var menuId = edit.getMessageId();
            if (edit.getReplyMarkup() instanceof InlineKeyboardMarkup markup && hasButtons(markup)) {
                menus.remove(menuId);
                menus.add(menuId);
                menuButtons.remove(menuId);
                menuButtons.put(menuId, inlineButtons(markup));
            } else {
                menus.remove(menuId);
                menuButtons.remove(menuId);
            }
            return null;
        }).when(mock).edit(any(EditMessageText.class));

        doAnswer(invocation -> {
            var delete = invocation.getArgument(0, DeleteMessage.class);
            calls.add(new BotCall.DeletedMessage(delete.getMessageId()));
            var chatId = Long.valueOf(delete.getChatId());
            liveMenus(chatId).remove(delete.getMessageId());
            var menuButtons = liveInlineMenuButtons.get(chatId);
            if (menuButtons != null) {
                menuButtons.remove(delete.getMessageId());
            }
            return null;
        }).when(mock).delete(any(DeleteMessage.class));
    }

    /**
     * Id сообщений чата, которые по модели истории сейчас несут непустую inline-клавиатуру.
     */
    public List<Integer> liveInlineMenuIds(Long chatId) {
        var menus = liveInlineMenus.get(chatId);
        return menus == null ? List.of() : List.copyOf(menus);
    }

    /**
     * Id текущего (самого свежего по модели истории) inline-меню чата или {@code null}.
     */
    public Integer liveInlineMenuId(Long chatId) {
        var menus = liveInlineMenus.get(chatId);
        if (menus == null || menus.isEmpty()) {
            return null;
        }
        Integer last = null;
        for (var id : menus) {
            last = id;
        }
        return last;
    }

    /**
     * Текущие inline-кнопки каждого живого inline-меню чата: {@code messageId → кнопки}.
     */
    public Map<Integer, List<BotButton>> liveInlineMenuButtons(Long chatId) {
        var buttons = liveInlineMenuButtons.get(chatId);
        return buttons == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(buttons));
    }

    /**
     * Модель видимой reply-клавиатуры чата: тексты кнопок или {@link Optional#empty()}, если
     * клавиатура не видима.
     */
    public Optional<List<String>> replyKeyboard(Long chatId) {
        var buttons = replyKeyboards.get(chatId);
        return buttons == null ? Optional.empty() : Optional.of(List.copyOf(buttons));
    }

    public List<BotCall> calls() {
        return List.copyOf(calls);
    }

    public List<BotCall.SentMessage> messages() {
        return calls.stream()
                .filter(BotCall.SentMessage.class::isInstance)
                .map(BotCall.SentMessage.class::cast)
                .toList();
    }

    public List<BotCall.SentDocument> documents() {
        return calls.stream()
                .filter(BotCall.SentDocument.class::isInstance)
                .map(BotCall.SentDocument.class::cast)
                .toList();
    }

    public List<BotCall.SentVideo> videos() {
        return calls.stream()
                .filter(BotCall.SentVideo.class::isInstance)
                .map(BotCall.SentVideo.class::cast)
                .toList();
    }

    public List<BotCall.EditedMessage> edits() {
        return calls.stream()
                .filter(BotCall.EditedMessage.class::isInstance)
                .map(BotCall.EditedMessage.class::cast)
                .toList();
    }

    public List<BotCall.DeletedMessage> deletes() {
        return calls.stream()
                .filter(BotCall.DeletedMessage.class::isInstance)
                .map(BotCall.DeletedMessage.class::cast)
                .toList();
    }

    public BotCall.SentMessage lastMessage() {
        var messages = messages();
        return messages.isEmpty() ? null : messages.get(messages.size() - 1);
    }

    public int lastMessageId() {
        return lastMessageId;
    }

    /**
     * Очищает только список перехваченных вызовов. Счётчик синтетических id, {@code lastMessageId}
     * и модель истории чата сохраняются, чтобы id из контекста чата не совпал с новым id.
     */
    public void reset() {
        calls.clear();
    }

    private LinkedHashSet<Integer> liveMenus(Long chatId) {
        return liveInlineMenus.computeIfAbsent(chatId, ignored -> new LinkedHashSet<>());
    }

    private static boolean hasButtons(InlineKeyboardMarkup markup) {
        return markup.getKeyboard() != null
                && markup.getKeyboard().stream().anyMatch(row -> row != null && !row.isEmpty());
    }

    private static List<BotButton> inlineButtons(InlineKeyboardMarkup markup) {
        return markup.getKeyboard().stream()
                .filter(row -> row != null)
                .flatMap(row -> row.stream()
                        .map(button -> new BotButton(button.getText(), button.getCallbackData())))
                .toList();
    }

    private static List<String> replyButtons(ReplyKeyboardMarkup markup) {
        if (markup.getKeyboard() == null) {
            return List.of();
        }
        return markup.getKeyboard().stream()
                .filter(row -> row != null)
                .flatMap(row -> row.stream().map(KeyboardButton::getText))
                .toList();
    }

    private static BotCall.SentMessage toSentMessage(int id, SendMessage message) {
        var chatId = Long.valueOf(message.getChatId());
        var markup = message.getReplyMarkup();
        if (markup instanceof ReplyKeyboardMarkup replyKeyboardMarkup) {
            return new BotCall.SentMessage(id, message.getText(), KeyboardKind.REPLY, List.of(),
                    replyButtons(replyKeyboardMarkup), chatId);
        }
        if (markup instanceof InlineKeyboardMarkup inlineKeyboardMarkup) {
            var inlineButtons = inlineKeyboardMarkup.getKeyboard().stream()
                    .map(row -> row.stream()
                            .map(button -> new BotButton(button.getText(), button.getCallbackData()))
                            .toList())
                    .toList();
            return new BotCall.SentMessage(id, message.getText(), KeyboardKind.INLINE, inlineButtons, List.of(),
                    chatId);
        }
        return new BotCall.SentMessage(id, message.getText(), KeyboardKind.NONE, List.of(), List.of(), chatId);
    }

    private static BotCall.SentDocument toSentDocument(SendDocument document) {
        var inputFile = document.getDocument();
        var fileName = inputFile.getMediaName() != null ? inputFile.getMediaName() : inputFile.getAttachName();
        return new BotCall.SentDocument(fileName, readBytes(inputFile.getNewMediaStream()), document.getCaption());
    }

    private static BotCall.SentVideo toSentVideo(SendVideo video) {
        var inputFile = video.getVideo();
        var fileId = inputFile == null ? null : inputFile.getAttachName();
        return new BotCall.SentVideo(fileId, video.getCaption());
    }

    private static BotCall.EditedMessage toEditedMessage(EditMessageText edit) {
        var markup = edit.getReplyMarkup();
        var buttons = markup == null
                ? List.<List<BotButton>>of()
                : markup.getKeyboard().stream()
                        .map(row -> row.stream()
                                .map(button -> new BotButton(button.getText(), button.getCallbackData()))
                                .toList())
                        .toList();
        return new BotCall.EditedMessage(edit.getMessageId(), edit.getText(), buttons);
    }

    private static byte[] readBytes(InputStream in) {
        if (in == null) {
            return new byte[0];
        }
        try (in) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Message syntheticMessage(int id) {
        var message = new Message();
        message.setMessageId(id);
        return message;
    }
}
