package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.infrastructure.bot.InlineMenuPolicy.MenuTracking;
import java.util.List;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Commands;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_CUSTOM_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_WORD_SELECTION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DICTIONARY;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_INLINE_MENU_ID;
import static com.hydroyura.eta.chatbot.view.Messages.CHECKING_TOPIC;
import static com.hydroyura.eta.chatbot.view.Messages.GENERATING_DICTIONARY_PDF;
import static com.hydroyura.eta.chatbot.view.Messages.GENERATING_EXERCISE;
import static com.hydroyura.eta.chatbot.view.Messages.PLEASE_SEND_TEXT;
import static com.hydroyura.eta.chatbot.view.Messages.TRANSLATING_WORD;
import static com.hydroyura.eta.chatbot.view.Messages.UNEXPECTED_ERROR;
import static com.hydroyura.eta.chatbot.view.Messages.VIDEO_UNAVAILABLE;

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

    private final CommandMenuSynchronizer commandMenuSynchronizer;

    public EnglishTutorBot(@Value("${telegram.bot.token}") String botToken,
            @Value("${telegram.bot.username}") String botUsername,
            ChatService chatService, UpdateParser updateParser,
            SendMessageConverter converter, StateMachine stateMachine,
            ResponseSender responseSender, BotErrorMapper botErrorMapper,
            BotHealthMetrics botHealthMetrics, CommandMenuSynchronizer commandMenuSynchronizer) {
        super(botToken);
        this.botUsername = botUsername;
        this.chatService = chatService;
        this.updateParser = updateParser;
        this.converter = converter;
        this.stateMachine = stateMachine;
        this.responseSender = responseSender;
        this.botErrorMapper = botErrorMapper;
        this.botHealthMetrics = botHealthMetrics;
        this.commandMenuSynchronizer = commandMenuSynchronizer;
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

            // 2. снапшот активного inline-меню до перехода (design D4, fail-soft)
            var trackedBefore = trackedMenuId(chat, chatId);

            // 2.1 показать индикатор длительной обработки (если предстоит долгая операция)
            var progressMessageId = showProcessingIndicator(chat, parsedAction, chatId);

            // 3. perform action in chat
            var oldState = chat.getState();
            try {
                var result = stateMachine.applyAction(chat, parsedAction);
                // Экспорт словаря сохраняет индикатор до доставки результата; остальные — до ответа.
                if (!isDictionaryExport(oldState, parsedAction)) {
                    deleteProcessingIndicator(chatId, progressMessageId);
                    progressMessageId = null;
                }
                var newState = chat.getState();

                // 4. план активного inline-меню и применение известного до доставки отслеживания
                var menuPlan = InlineMenuPolicy.plan(trackedBefore, oldState != newState, result);
                applyTrackingBeforeDelivery(chat, trackedBefore, menuPlan.tracking());

                // 5. save chat
                chatService.save(chat);

                // 6. delete stale inline messages (cleanup signal + previous active menu), fail-soft
                deleteStaleMessages(chatId, menuPlan.deleteBeforeDelivery());

                // 7. remove reply keyboard by the single policy decision (leaving lesson/
                // ACTIVE, entering ACTIVE); at most once per update (issue #151, design D2)
                if (ReplyKeyboardPolicy.shouldRemove(oldState, newState)) {
                    removeReplyKeyboard(chatId);
                }

                // 8. send documents / send/edit/delete message
                var sentMenuId = deliver(result, chatId);

                // 9. записать id нового активного inline-меню после доставки (fail-soft)
                if (menuPlan.tracking() instanceof MenuTracking.TrackSent && sentMenuId != null) {
                    chat.put(ACTIVE_INLINE_MENU_ID, sentMenuId);
                    saveTrackingFailSoft(chat, chatId);
                }

                // 10. синхронизировать нативное меню команд после доставки ответа на /start (fail-soft, #148)
                syncCommandMenuAfterStart(parsedAction, chatId);
            } finally {
                deleteProcessingIndicator(chatId, progressMessageId);
            }
        } catch (Exception e) {
            handleError(e, chat, chatId);
        }
    }

    /**
     * Синхронизирует нативное меню команд для чата после успешной обработки и доставки ответа на
     * точный {@code /start} (design D7, #148). {@code /start@<bot>} и {@code /start <payload>} не
     * совпадают с {@link Commands#START} и меню не синхронизируют (принятое ограничение F6).
     * Сбой синхронизации локален (WARN) и не влияет на уже доставленный ответ.
     */
    private void syncCommandMenuAfterStart(Action parsedAction, Long chatId) {
        if (!(parsedAction instanceof Action.Command command) || !Commands.START.equals(command.command())) {
            return;
        }
        try {
            commandMenuSynchronizer.syncChat(chatId);
        } catch (Exception e) {
            log.warn("chatId={}: failed to sync command menu: {}", chatId, e.getMessage());
        }
    }

    /**
     * Доставляет результат стейт-машины пользователю. Единственная точка доставки основного
     * ответа — вызывается и happy-path конвейером, и повторной отрисовкой состояния.
     *
     * @return id последнего отправленного сообщения, у которого в исходном {@link ActionResult}
     *         непустая inline-клавиатура; {@code null}, если такого сообщения нет
     */
    private Integer deliver(ActionResult result, Long chatId) throws TelegramApiException {
        if (result instanceof ActionResult.SendDocuments sendDocuments) {
            for (var doc : sendDocuments.documents()) {
                responseSender.send(converter.convertDocument(doc, chatId));
            }
            var sent = responseSender.send(converter.convertTextWithInlineKeyboard(sendDocuments.text(),
                    sendDocuments.keyboard(), chatId));
            return InlineMenuPolicy.hasInlineButtons(sendDocuments.keyboard()) ? messageId(sent) : null;
        }
        if (result instanceof ActionResult.TextMessages textMessages) {
            Integer lastMenuId = null;
            for (var message : textMessages.messages()) {
                var sent = responseSender.send(converter.convertTextMessage(message.text(), message.keyboard(),
                        chatId));
                if (InlineMenuPolicy.hasInlineButtons(message.keyboard())) {
                    lastMenuId = messageId(sent);
                }
            }
            return lastMenuId;
        }
        var menuHasInlineButtons = result instanceof ActionResult.TextWithInlineKeyboard inline
                && InlineMenuPolicy.hasInlineButtons(inline.keyboard());
        var response = converter.convert(result, chatId);
        return switch (response) {
            case SendMessage msg -> {
                var sent = responseSender.send(msg);
                yield menuHasInlineButtons ? messageId(sent) : null;
            }
            case EditMessageText edit -> {
                responseSender.edit(edit);
                yield null;
            }
            case DeleteMessage delete -> {
                responseSender.delete(delete);
                yield null;
            }
            case SendDocument doc -> {
                responseSender.send(doc);
                yield null;
            }
            case SendVideo video -> {
                deliverVideo(video, chatId);
                yield null;
            }
            default -> throw new IllegalStateException("Unexpected response type: " + response.getClass());
        };
    }

    /**
     * Доставляет обучающий ролик (issue #113, design D3). Сбой отправки обрабатывается локально:
     * WARN и информационный ответ {@code VIDEO_UNAVAILABLE} без {@code ERROR}, без уведомления
     * {@code UNEXPECTED_ERROR}, без re-render и без изменения отслеживания активного inline-меню.
     * Сбой самого информационного сообщения тоже локален (WARN, без исключения наружу).
     */
    private void deliverVideo(SendVideo video, Long chatId) {
        try {
            responseSender.send(video);
        } catch (Exception e) {
            log.warn("chatId={}: failed to deliver learning video: {}", chatId, e.getMessage());
            sendVideoUnavailable(chatId);
        }
    }

    private void sendVideoUnavailable(Long chatId) {
        try {
            responseSender.send(SendMessage.builder()
                    .chatId(chatId.toString())
                    .text(VIDEO_UNAVAILABLE)
                    .build());
        } catch (Exception e) {
            log.warn("chatId={}: failed to send video unavailable notice: {}", chatId, e.getMessage());
        }
    }

    private static Integer messageId(Message sent) {
        return sent == null ? null : sent.getMessageId();
    }

    /**
     * Читает отслеживаемый id активного inline-меню из контекста чата fail-soft (design D6):
     * повреждённое значение (несовпадение типа) логируется WARN и удаляется из контекста.
     */
    private Integer trackedMenuId(Chat chat, Long chatId) {
        try {
            return chat.get(ACTIVE_INLINE_MENU_ID, Integer.class);
        } catch (RuntimeException e) {
            log.warn("chatId={}: corrupted active inline menu id in chat context, resetting: {}", chatId,
                    e.getMessage());
            chat.remove(ACTIVE_INLINE_MENU_ID);
            return null;
        }
    }

    /**
     * Применяет к {@link Chat} отслеживание, известное до доставки (design D4 шаг 5): при
     * {@code Keep} восстанавливает снапшот (страховка от очистки контекста переходом).
     */
    private static void applyTrackingBeforeDelivery(Chat chat, Integer trackedBefore, MenuTracking tracking) {
        switch (tracking) {
            case MenuTracking.Keep ignored -> {
                if (trackedBefore != null) {
                    chat.put(ACTIVE_INLINE_MENU_ID, trackedBefore);
                }
            }
            case MenuTracking.Clear ignored -> chat.remove(ACTIVE_INLINE_MENU_ID);
            case MenuTracking.TrackSent ignored -> chat.remove(ACTIVE_INLINE_MENU_ID);
            case MenuTracking.Track(var messageId) -> chat.put(ACTIVE_INLINE_MENU_ID, messageId);
        }
    }

    /**
     * Удаляет устаревшие inline-сообщения (сигнал «Назад» и предыдущее активное меню) до доставки
     * нового экрана. Сбой каждого удаления логируется WARN и не прерывает конвейер (design D5/D6).
     */
    private void deleteStaleMessages(Long chatId, List<Integer> messageIds) {
        for (var messageId : messageIds) {
            try {
                responseSender.delete(DeleteMessage.builder()
                        .chatId(chatId.toString())
                        .messageId(messageId)
                        .build());
            } catch (Exception e) {
                log.warn("chatId={}: failed to delete stale inline message {}: {}", chatId, messageId,
                        e.getMessage());
            }
        }
    }

    /**
     * Дополнительное сохранение чата после доставки нового inline-меню: сбой логируется WARN и
     * не приводит к уведомлению об ошибке или повторной отрисовке (design D6).
     */
    private void saveTrackingFailSoft(Chat chat, Long chatId) {
        try {
            chatService.save(chat);
        } catch (RuntimeException e) {
            log.warn("chatId={}: failed to persist active inline menu id: {}", chatId, e.getMessage());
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
            var sentMenuId = deliver(stateMachine.render(chat), chatId);
            if (sentMenuId != null) {
                chat.put(ACTIVE_INLINE_MENU_ID, sentMenuId);
                saveTrackingFailSoft(chat, chatId);
            }
        } catch (Exception e) {
            log.error("chatId={}", chatId, e);
        }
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
        if (isDictionaryExport(chat.getState(), action)) {
            return GENERATING_DICTIONARY_PDF;
        }
        if (chat.getState() == AWAITING_EXERCISE_WORD_SELECTION
                && action instanceof Action.Callback callback
                && (Callbacks.EXERCISE_WORD_DONE.equals(callback.prefix())
                        || Callbacks.EXERCISE_WORD_CONTINUE.equals(callback.prefix()))) {
            return GENERATING_EXERCISE;
        }
        if (chat.getState() == AWAITING_CUSTOM_TOPIC && action instanceof Action.Input) {
            return CHECKING_TOPIC;
        }
        if (chat.getState() == IN_LESSON && action instanceof Action.Input) {
            return TRANSLATING_WORD;
        }
        if (chat.getState() == AWAITING_POS && action instanceof Action.Callback callback
                && Callbacks.POS.equals(callback.prefix())) {
            return TRANSLATING_WORD;
        }
        return null;
    }

    private static boolean isDictionaryExport(ChatState state, Action action) {
        return state == STUDENT_DICTIONARY && action instanceof Action.Callback callback
                && Callbacks.WORD_DICTIONARY_PDF.equals(callback.prefix());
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
            log.warn("Failed to delete processing indicator for chatId={}, messageId={}: {}",
                    chatId, messageId, e.getMessage());
        }
    }
}
