package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.InlineButton;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.io.ByteArrayInputStream;
import java.util.List;

@Component
public final class SendMessageConverter {

    private static final int TELEGRAM_MESSAGE_TEXT_LIMIT = 4096;

    public Object convert(ActionResult result, Long chatId) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> buildText(chatId, text);
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> buildInline(chatId, text,
                    keyboard);
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> buildReply(chatId,
                    text, keyboard);
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> buildEdit(chatId, messageId,
                    text, keyboard);
            case ActionResult.DeleteMessage(var messageId) -> buildDelete(chatId, messageId);
            case ActionResult.SendDocument doc -> convertDocument(doc, chatId);
            case ActionResult.SendDocuments ignored -> throw new IllegalArgumentException(
                    "SendDocuments must be handled separately");
            case ActionResult.SendVideo video -> convertVideo(video, chatId);
            case ActionResult.TextMessages ignored -> throw new IllegalArgumentException(
                    "TextMessages must be handled separately");
        };
    }

    /**
     * Конвертирует обучающий ролик (issue #113) в Telegram {@code SendVideo} по {@code file_id}:
     * {@link InputFile} создаётся по строковому идентификатору без потока и байтов, {@code parse_mode}
     * не задаётся (plain text).
     */
    public SendVideo convertVideo(ActionResult.SendVideo video, Long chatId) {
        return SendVideo.builder()
                .chatId(chatId.toString())
                .video(new InputFile(video.fileId()))
                .caption(video.caption())
                .build();
    }

    public SendDocument convertDocument(ActionResult.SendDocument doc, Long chatId) {
        return SendDocument.builder()
                .chatId(chatId.toString())
                .caption(doc.caption())
                .document(new InputFile(new ByteArrayInputStream(doc.content()), doc.fileName()))
                .build();
    }

    public SendMessage convertTextWithInlineKeyboard(String text, List<List<InlineButton>> keyboard, Long chatId) {
        return buildInline(chatId, text, keyboard);
    }

    public SendMessage convertTextMessage(String text, List<List<InlineButton>> keyboard, Long chatId) {
        return keyboard.isEmpty() ? buildText(chatId, text) : buildInline(chatId, text, keyboard);
    }

    private SendMessage buildText(Long chatId, String text) {
        return SendMessage.builder()
                .chatId(chatId.toString())
                .text(truncateText(text))
                .build();
    }

    private SendMessage buildInline(Long chatId, String text, List<List<InlineButton>> keyboard) {
        var telegramKeyboard = keyboard.stream()
                .map(row -> row.stream()
                        .map(btn -> InlineKeyboardButton.builder()
                                .text(btn.text())
                                .callbackData(btn.callbackData())
                                .build())
                        .toList())
                .map(row -> (List<InlineKeyboardButton>) row)
                .toList();

        return SendMessage.builder()
                .chatId(chatId.toString())
                .text(truncateText(text))
                .replyMarkup(new InlineKeyboardMarkup(telegramKeyboard))
                .build();
    }

    private SendMessage buildReply(Long chatId, String text, List<List<String>> keyboard) {
        var telegramKeyboard = keyboard.stream()
                .map(row -> {
                    var keyboardRow = new KeyboardRow();
                    row.forEach(keyboardRow::add);
                    return keyboardRow;
                })
                .toList();

        return SendMessage.builder()
                .chatId(chatId.toString())
                .text(truncateText(text))
                .replyMarkup(ReplyKeyboardMarkup.builder()
                        .keyboard(telegramKeyboard)
                        .resizeKeyboard(true)
                        .build())
                .build();
    }

    private EditMessageText buildEdit(Long chatId, int messageId, String text, List<List<InlineButton>> keyboard) {
        var telegramKeyboard = keyboard.stream()
                .map(row -> row.stream()
                        .map(btn -> InlineKeyboardButton.builder()
                                .text(btn.text())
                                .callbackData(btn.callbackData())
                                .build())
                        .toList())
                .map(row -> (List<InlineKeyboardButton>) row)
                .toList();

        return EditMessageText.builder()
                .chatId(chatId.toString())
                .messageId(messageId)
                .text(truncateText(text))
                .replyMarkup(new InlineKeyboardMarkup(telegramKeyboard))
                .build();
    }

    public DeleteMessage buildDelete(Long chatId, int messageId) {
        return DeleteMessage.builder()
                .chatId(chatId.toString())
                .messageId(messageId)
                .build();
    }

    private String truncateText(String text) {
        if (text == null || text.length() <= TELEGRAM_MESSAGE_TEXT_LIMIT) {
            return text;
        }
        var truncated = text.substring(0, TELEGRAM_MESSAGE_TEXT_LIMIT);
        if (Character.isHighSurrogate(truncated.charAt(truncated.length() - 1))) {
            truncated = truncated.substring(0, truncated.length() - 1);
        }
        return truncated;
    }
}
