package com.hydroyura.eta.chatbot.domain.action;

import java.util.List;

public sealed interface ActionResult
        permits ActionResult.TextResponse,
        ActionResult.TextWithInlineKeyboard,
        ActionResult.TextWithReplyKeyboard,
        ActionResult.EditMessageText,
        ActionResult.DeleteMessage,
        ActionResult.SendDocument,
        ActionResult.SendDocuments,
        ActionResult.SendVideo,
        ActionResult.TextMessages {

    /**
     * Сигнал очистки устаревшего сообщения (например, inline-клавиатуры), не привязанный к типу
     * разметки ответа: {@code cleanupMessageId} — id сообщения, которое конвейер должен удалить
     * до доставки самого ответа.
     */
    interface WithCleanup {

        Integer cleanupMessageId();
    }

    record TextResponse(String text, Integer cleanupMessageId) implements ActionResult, WithCleanup {

        public TextResponse(String text) {
            this(text, null);
        }
    }

    record InlineButton(String text, String callbackData) {
    }

    record TextWithInlineKeyboard(String text, List<List<InlineButton>> keyboard, Integer cleanupMessageId) implements
            ActionResult, WithCleanup {

        public TextWithInlineKeyboard(String text, List<List<InlineButton>> keyboard) {
            this(text, keyboard, null);
        }
    }

    record TextWithReplyKeyboard(String text, List<List<String>> keyboard, Integer cleanupMessageId) implements
            ActionResult, WithCleanup {
    }

    record EditMessageText(int messageId, String text, List<List<InlineButton>> keyboard) implements ActionResult {
    }

    record DeleteMessage(int messageId) implements ActionResult {
    }

    record SendDocument(String fileName, byte[] content, String caption) implements ActionResult {
    }

    record SendDocuments(List<SendDocument> documents, String text, List<List<InlineButton>> keyboard) implements
            ActionResult {
    }

    /**
     * Обучающий ролик (issue #113): Telegram-вызов {@code SendVideo} по готовому {@code file_id}
     * с подписью. Байты видео не передаются, {@code video_note} не используется.
     */
    record SendVideo(String fileId, String caption) implements ActionResult {
    }

    record TextMessage(String text, List<List<InlineButton>> keyboard) {
    }

    record TextMessages(List<TextMessage> messages) implements ActionResult {
    }
}
