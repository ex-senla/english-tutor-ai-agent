package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.view.Callbacks;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_CUSTOM_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_WORD_SELECTION;
import static com.hydroyura.eta.chatbot.view.Messages.CHECKING_TOPIC;
import static com.hydroyura.eta.chatbot.view.Messages.GENERATING_EXERCISE;
import static com.hydroyura.eta.chatbot.view.Messages.PLEASE_SEND_TEXT;
import static com.hydroyura.eta.chatbot.view.Messages.UNEXPECTED_ERROR;

@Slf4j
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class EnglishTutorBot extends TelegramLongPollingBot {

    private final String botUsername;

    private final ChatService chatService;

    private final UpdateParser updateParser;

    private final SendMessageConverter converter;

    private final StateMachine stateMachine;

    private final ResponseSender responseSender;

    private final BotErrorMapper botErrorMapper;

    private final BotHealthMetrics botHealthMetrics;

    public EnglishTutorBot(@Value("${telegram.bot.token}") String botToken,
            @Value("${telegram.bot.username}") String botUsername,
            ChatService chatService, UpdateParser updateParser,
            SendMessageConverter converter, StateMachine stateMachine,
            ResponseSender responseSender, BotErrorMapper botErrorMapper,
            BotHealthMetrics botHealthMetrics) {
        super(botToken);
        this.botUsername = botUsername;
        this.chatService = chatService;
        this.updateParser = updateParser;
        this.converter = converter;
        this.stateMachine = stateMachine;
        this.responseSender = responseSender;
        this.botErrorMapper = botErrorMapper;
        this.botHealthMetrics = botHealthMetrics;
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public void onUpdateReceived(Update update) {
        botHealthMetrics.updateReceived();

        // skip non-actionable updates (bot kicked, chat member changes, etc.)
        if (update.hasMyChatMember()) {
            var status = update.getMyChatMember().getNewChatMember().getStatus();
            var chatId = update.getMyChatMember().getChat().getId();
            log.info("my_chat_member update: chatId={}, status={}", chatId, status);
            return;
        }

        Chat chat = null;
        Long chatId = null;
        try {
            // 0. acknowledge callback query to dismiss the button loading state (issue #41)
            if (update.hasCallbackQuery()) {
                answerCallbackQuery(update.getCallbackQuery());
            }

            // 0.1 guard: callback query without message has no chatId in payload; nothing to answer
            if (update.hasCallbackQuery() && update.getCallbackQuery().getMessage() == null) {
                log.warn("Callback query has no message, chatId unavailable; skipping update");
                return;
            }

            // 0.2 parse update to select action (before chat lookup: parser needs no chat)
            var action = updateParser.parseUpdate(update);

            // 0.3 non-text updates (sticker/voice/photo/caption-only): one hint, no state machine / chat mutation
            if (action.isEmpty()) {
                if (update.hasMessage()) {
                    var localChatId = extractChatId(update);
                    responseSender.send(SendMessage.builder()
                            .chatId(localChatId.toString())
                            .text(PLEASE_SEND_TEXT)
                            .build());
                } else {
                    log.warn("Non-actionable update without message; skipping");
                }
                return;
            }

            // 0.4 get chatId
            chatId = extractChatId(update);
            // 1. get chat
            chat = chatService.getOrCreate(chatId);

            var parsedAction = action.get();

            // 2.1 показать индикатор длительной обработки (если предстоит долгая операция)
            var progressMessageId = showProcessingIndicator(chat, parsedAction, chatId);

            // 3. perform action in chat
            var oldState = chat.getState();
            var result = stateMachine.applyAction(chat, parsedAction);
            var newState = chat.getState();

            // 3.1 удалить сообщение-индикатор после завершения обработки
            deleteProcessingIndicator(chatId, progressMessageId);

            // 4. save chat
            chatService.save(chat);

            // 5. prepare response
            // (вычисляется ниже, после обработки батч-отправки документов)

            // 6. delete old inline-keyboard message if requested
            if (result instanceof ActionResult.WithCleanup cleanup && cleanup.cleanupMessageId() != null) {
                var delete = DeleteMessage.builder()
                        .chatId(chatId.toString())
                        .messageId(cleanup.cleanupMessageId())
                        .build();
                responseSender.delete(delete);
            }

            // 7. remove reply keyboard when entering ACTIVE or leaving ACTIVE / IN_LESSON state
            if (newState == ChatState.ACTIVE && oldState != ChatState.ACTIVE) {
                removeReplyKeyboard(chatId);
            }
            if (isFromStateWithReplyKeyboard(oldState, newState)) {
                removeReplyKeyboard(chatId);
            }

            // 8. send documents / send/edit/delete message
            deliver(result, chatId);
        } catch (Exception e) {
            handleError(e, chat, chatId);
        }
    }

    /**
     * Доставляет результат стейт-машины пользователю. Единственная точка доставки основного
     * ответа — вызывается и happy-path конвейером, и повторной отрисовкой состояния.
     */
    private void deliver(ActionResult result, Long chatId) throws TelegramApiException {
        if (result instanceof ActionResult.SendDocuments sendDocuments) {
            for (var doc : sendDocuments.documents()) {
                responseSender.send(converter.convertDocument(doc, chatId));
            }
            responseSender.send(converter.convertTextWithInlineKeyboard(sendDocuments.text(), sendDocuments.keyboard(),
                    chatId));
            return;
        }
        if (result instanceof ActionResult.TextMessages textMessages) {
            for (var message : textMessages.messages()) {
                responseSender.send(converter.convertTextMessage(message.text(), message.keyboard(), chatId));
            }
            return;
        }
        var response = converter.convert(result, chatId);
        switch (response) {
            case SendMessage msg -> responseSender.send(msg);
            case EditMessageText edit -> responseSender.edit(edit);
            case DeleteMessage delete -> responseSender.delete(delete);
            case SendDocument doc -> responseSender.send(doc);
            default -> throw new IllegalStateException("Unexpected response type: " + response.getClass());
        }
    }

    private void handleError(Throwable e, Chat chat, Long chatId) {
        switch (botErrorMapper.map(e)) {
            case DOMAIN -> {
                log.warn("chatId={}: domain error: {}", chatId, e.getMessage());
                sendNotice(chatId);
            }
            case SEND -> {
                log.warn("chatId={}: Telegram send failure: {}", chatId, e.getMessage());
                reRender(chat, chatId);
            }
            case UNEXPECTED -> {
                log.error("chatId={}", chatId, e);
                sendNotice(chatId);
            }
        }
    }

    private void sendNotice(Long chatId) {
        if (chatId == null) {
            log.warn("Cannot send error notice: chatId unavailable");
            return;
        }
        try {
            responseSender.send(SendMessage.builder()
                    .chatId(chatId.toString())
                    .text(UNEXPECTED_ERROR)
                    .build());
        } catch (Exception e) {
            log.error("chatId={}: failed to send error notice", chatId, e);
        }
    }

    private void reRender(Chat chat, Long chatId) {
        if (chat == null || chatId == null) {
            log.warn("Cannot re-render: chat/chatId unavailable (chat={}, chatId={})", chat, chatId);
            return;
        }
        try {
            deliver(stateMachine.render(chat), chatId);
        } catch (Exception e) {
            log.error("chatId={}", chatId, e);
        }
    }

    private static boolean isFromStateWithReplyKeyboard(ChatState oldState, ChatState newState) {
        return (oldState == ChatState.ACTIVE && newState != ChatState.ACTIVE)
                || (oldState == ChatState.IN_LESSON && newState != ChatState.IN_LESSON
                        && newState != ChatState.ACTIVE);
    }

    /**
     * Отправляет и сразу удаляет служебное сообщение {@code ReplyKeyboardRemove}, скрывая
     * устаревшую reply-клавиатуру. Отказ отправки/удаления не ломает конвейер (warn-лог).
     */
    private void removeReplyKeyboard(Long chatId) {
        try {
            var remove = SendMessage.builder()
                    .chatId(chatId.toString())
                    .text("...")
                    .replyMarkup(ReplyKeyboardRemove.builder().removeKeyboard(true).build())
                    .build();
            var removed = responseSender.send(remove);
            responseSender.delete(converter.buildDelete(chatId, removed.getMessageId()));
        } catch (Exception e) {
            log.warn("chatId={}: failed to remove reply keyboard: {}", chatId, e.getMessage());
        }
    }

    /**
     * Отвечает на callback query, чтобы клиент Telegram убрал индикатор загрузки с нажатой
     * inline-кнопки. Отказ при ответе не должен ломать основной конвейер обработки Update.
     */
    private void answerCallbackQuery(org.telegram.telegrambots.meta.api.objects.CallbackQuery callbackQuery) {
        var queryId = callbackQuery.getId();
        if (queryId == null || queryId.isBlank()) {
            return;
        }
        try {
            responseSender.answerCallbackQuery(queryId);
        } catch (Exception e) {
            log.warn("Failed to answer callback query {}: {}", queryId, e.getMessage());
        }
    }

    /**
     * Извлекает {@code chatId} из апдейта. Инвариант: guard для callback без сообщения
     * (задача 3.1) обязан выполняться ДО {@code extractChatId}; null-safe ветка ниже —
     * defence-in-depth и в штатном порядке недостижима.
     */
    private Long extractChatId(Update update) {
        if (update.hasMessage()) {
            return update.getMessage().getChatId();
        }
        if (update.hasCallbackQuery()) {
            var callbackQuery = update.getCallbackQuery();
            if (callbackQuery.getMessage() == null) {
                throw new IllegalArgumentException("Callback query has no message: chatId unavailable");
            }
            return callbackQuery.getMessage().getChatId();
        }
        throw new IllegalArgumentException("Update has neither message nor callback query");
    }

    /**
     * Показывает в чате сообщение-индикатор длительной операции, возвращая идентификатор
     * отправленного сообщения, чтобы удалить его после завершения. Возвращает {@code null},
     * если индикатор не требуется.
     */
    private Integer showProcessingIndicator(Chat chat, Action action, Long chatId) {
        var indicator = indicatorFor(chat, action);
        if (indicator == null) {
            return null;
        }
        try {
            var sent = responseSender.send(SendMessage.builder()
                    .chatId(chatId.toString())
                    .text(indicator)
                    .build());
            return sent.getMessageId();
        } catch (Exception e) {
            log.warn("Failed to send processing indicator for chatId={}: {}", chatId, e.getMessage());
            return null;
        }
    }

    String indicatorFor(Chat chat, Action action) {
        if (chat.getState() == AWAITING_EXERCISE_WORD_SELECTION
                && action instanceof Action.Callback callback
                && (Callbacks.EXERCISE_WORD_DONE.equals(callback.prefix())
                        || Callbacks.EXERCISE_WORD_CONTINUE.equals(callback.prefix()))) {
            return GENERATING_EXERCISE;
        }
        if (chat.getState() == AWAITING_CUSTOM_TOPIC && action instanceof Action.Input) {
            return CHECKING_TOPIC;
        }
        return null;
    }

    /**
     * Удаляет сообщение-индикатор, если оно было отправлено.
     */
    private void deleteProcessingIndicator(Long chatId, Integer messageId) {
        if (messageId == null) {
            return;
        }
        try {
            responseSender.delete(DeleteMessage.builder()
                    .chatId(chatId.toString())
                    .messageId(messageId)
                    .build());
        } catch (Exception e) {
            log.warn("Failed to delete generation indicator for chatId={}, messageId={}: {}",
                    chatId, messageId, e.getMessage());
        }
    }
}
