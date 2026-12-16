package com.hydroyura.eta.chatbot.infrastructure.bot;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.InlineButton;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Конвейер {@code EnglishTutorBot}: жизненный цикл reply-клавиатуры урока (шаг 7) — одна точка
 * снятия по правилу «выход из урока/ACTIVE, вход в ACTIVE», не более одного снятия за апдейт
 * (issue #151, test-plan TP-09…TP-18, design D2/D10).
 *
 * <p>Ключевые ассерты (число служебных {@code "..."} и порядок вызовов) используют только
 * существующий API и литерал {@code "..."}, чтобы тест компилировался и был красным на базовом
 * main-коде (red-before-fix, TP-91).</p>
 */
class EnglishTutorBotReplyKeyboardTest {

    private static final Long CHAT_ID = 777L;

    private static final String REMOVE_TEXT = "...";

    private static final List<List<InlineButton>> KB = List.of(List.of(new InlineButton("Открыть", "open")));

    private ResponseSender responseSender;

    private ChatService chatService;

    private UpdateParser updateParser;

    private SendMessageConverter converter;

    private StateMachine stateMachine;

    private Chat chat;

    private EnglishTutorBot bot;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() throws Exception {
        responseSender = mock(ResponseSender.class);
        chatService = mock(ChatService.class);
        updateParser = mock(UpdateParser.class);
        converter = new SendMessageConverter();
        stateMachine = mock(StateMachine.class);
        chat = Chat.ofDefaults(new ChatId(CHAT_ID));

        bot = new EnglishTutorBot("test-token", "test-bot", chatService, updateParser, converter, stateMachine,
                responseSender, new BotErrorMapper(), mock(BotHealthMetrics.class), mock(
                        CommandMenuSynchronizer.class));

        when(chatService.getOrCreate(anyLong())).thenReturn(chat);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Input("hello")));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(100));

        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        botLogger().detachAppender(appender);
    }

    @Test
    void startFromLessonSubstateShouldRemoveReplyKeyboardExactlyOnce() throws Exception {
        chat.updateState(ChatState.AWAITING_POS);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.ACTIVE, new ActionResult.TextWithInlineKeyboard("Главное меню", KB));

        bot.onUpdateReceived(textUpdate());

        var removalMessages = removalMessages();
        assertThat(removalMessages).hasSize(1);
        assertThat(removalMessages.get(0).getReplyMarkup()).isInstanceOf(ReplyKeyboardRemove.class);
        assertThat(((ReplyKeyboardRemove) removalMessages.get(0).getReplyMarkup()).getRemoveKeyboard()).isTrue();
        assertThat(removalMessages.get(0).getText()).isEqualTo(REMOVE_TEXT);

        var deletes = capturedDeletes();
        assertThat(deletes).hasSize(1);
        assertThat(deletes.get(0).getMessageId()).isEqualTo(6);
    }

    @Test
    void inLessonToTranslationChoiceShouldNotRemoveReplyKeyboard() throws Exception {
        chat.updateState(ChatState.IN_LESSON);
        applyResultChangingStateTo(ChatState.AWAITING_TRANSLATION_CHOICE,
                new ActionResult.TextWithInlineKeyboard("Выберите перевод", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).isEmpty();
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(100);
        assertThat(capturedMessages()).extracting(SendMessage::getText)
                .anyMatch(Messages.TRANSLATING_WORD::equals)
                .anyMatch("Выберите перевод"::equals);
    }

    @Test
    void translationChoiceToInLessonShouldNotRemoveReplyKeyboard() throws Exception {
        chat.updateState(ChatState.AWAITING_TRANSLATION_CHOICE);
        applyResultChangingStateTo(ChatState.IN_LESSON,
                new ActionResult.TextWithInlineKeyboard("Слово добавлено", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).isEmpty();
        assertThat(capturedDeletes()).isEmpty();
    }

    @Test
    void finishFromDedupSubstateShouldRemoveReplyKeyboardBeforeDeliveryInOrder() throws Exception {
        chat.updateState(ChatState.AWAITING_DEDUP);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.STUDENT_OPTIONS,
                new ActionResult.TextWithInlineKeyboard("🏁 Урок завершён!", KB));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        order.verify(responseSender).send(argThat((SendMessage message) -> isRemovalMessage(message)));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 6));
        order.verify(responseSender).send(argThat((SendMessage message) -> isSummaryMessage(message)));
        assertThat(removalMessages()).hasSize(1);
    }

    @Test
    void manualTranslationToActiveShouldRemoveKeyboardOnce() throws Exception {
        chat.updateState(ChatState.AWAITING_MANUAL_TRANSLATION);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.ACTIVE, new ActionResult.TextWithInlineKeyboard("Главное меню", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).hasSize(1);
        assertThat(capturedDeletes()).hasSize(1);
    }

    @Test
    void translationChoiceToActiveShouldRemoveKeyboardOnce() throws Exception {
        chat.updateState(ChatState.AWAITING_TRANSLATION_CHOICE);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.ACTIVE, new ActionResult.TextWithInlineKeyboard("Главное меню", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).hasSize(1);
        assertThat(capturedDeletes()).hasSize(1);
    }

    @Test
    void activeToStudentNameShouldRemoveKeyboardOnce() throws Exception {
        chat.updateState(ChatState.ACTIVE);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.AWAITING_STUDENT_NAME, new ActionResult.TextResponse("Введите имя"));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).hasSize(1);
        assertThat(capturedDeletes()).hasSize(1);
    }

    @Test
    void activeToAccountShouldRemoveKeyboardOnce() throws Exception {
        chat.updateState(ChatState.ACTIVE);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.ACCOUNT, new ActionResult.TextWithInlineKeyboard("Кабинет", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).hasSize(1);
    }

    @Test
    void inLessonToStudentOptionsShouldRemoveKeyboardOnce() throws Exception {
        chat.updateState(ChatState.IN_LESSON);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Command("/finishlesson")));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.STUDENT_OPTIONS,
                new ActionResult.TextWithInlineKeyboard("🏁 Урок завершён!", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).hasSize(1);
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(6);
        assertThat(capturedMessages()).extracting(SendMessage::getText)
                .noneMatch(Messages.TRANSLATING_WORD::equals);
    }

    @Test
    void inLessonToActiveShouldRemoveKeyboardExactlyOnce() throws Exception {
        chat.updateState(ChatState.IN_LESSON);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Command("/start")));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.ACTIVE, new ActionResult.TextWithInlineKeyboard("Главное меню", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).hasSize(1);
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(6);
        assertThat(capturedMessages()).extracting(SendMessage::getText)
                .noneMatch(Messages.TRANSLATING_WORD::equals);
    }

    @Test
    void stateNotChangedShouldNotRemoveReplyKeyboard() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        givenResult(new ActionResult.TextResponse("Используйте кнопки ниже"));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).isEmpty();
        assertThat(capturedDeletes()).isEmpty();
    }

    @Test
    void inLessonToInLessonInformationalResponseShouldNotRemoveOrResendKeyboard() throws Exception {
        chat.updateState(ChatState.IN_LESSON);
        when(updateParser.parseUpdate(any()))
                .thenReturn(Optional.of(Action.callback("pos:noun", 424242)));
        givenResult(new ActionResult.TextResponse("ℹ️ Эта кнопка неактуальна на текущем экране."));

        bot.onUpdateReceived(textUpdate());

        assertThat(removalMessages()).isEmpty();
        var messages = capturedMessages();
        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).getReplyMarkup()).isNull();
        assertThat(messages).extracting(SendMessage::getText).noneMatch(Messages.TRANSLATING_WORD::equals);
    }

    @Test
    void removalFailureShouldLogWarnAndStillDeliverMainResponse() throws Exception {
        chat.updateState(ChatState.AWAITING_POS);
        doThrow(new TelegramApiException("remove boom")).when(responseSender)
                .send(argThat((SendMessage message) -> isRemovalMessage(message)));
        when(responseSender.send(argThat((SendMessage message) -> !isRemovalMessage(message))))
                .thenReturn(message(10));
        applyResultChangingStateTo(ChatState.STUDENT_OPTIONS,
                new ActionResult.TextWithInlineKeyboard("Сводка", KB));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender).send(argThat((SendMessage message) -> isSummaryMessage(message)));
        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("chatId=777").contains(
                    "failed to remove reply keyboard");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(capturedMessages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.getText()));
    }

    @Test
    void removalDeleteFailureShouldLogWarnAndStillDeliverMainResponse() throws Exception {
        chat.updateState(ChatState.AWAITING_POS);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        doThrow(new TelegramApiException("delete service boom")).when(responseSender)
                .delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 6));
        applyResultChangingStateTo(ChatState.STUDENT_OPTIONS,
                new ActionResult.TextWithInlineKeyboard("Сводка", KB));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender).send(argThat((SendMessage message) -> isSummaryMessage(message)));
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("chatId=777").contains(
                    "failed to remove reply keyboard");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(capturedMessages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.getText()));
    }

    private void givenResult(ActionResult result) {
        when(stateMachine.applyAction(any(), any())).thenReturn(result);
    }

    private void applyResultChangingStateTo(ChatState newState, ActionResult result) {
        when(stateMachine.applyAction(any(), any())).thenAnswer(invocation -> {
            chat.updateState(newState);
            return result;
        });
    }

    private List<SendMessage> removalMessages() throws Exception {
        return capturedMessages().stream()
                .filter(message -> REMOVE_TEXT.equals(message.getText()))
                .toList();
    }

    private List<SendMessage> capturedMessages() throws Exception {
        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, atLeast(0)).send(captor.capture());
        return new ArrayList<>(captor.getAllValues());
    }

    private List<DeleteMessage> capturedDeletes() throws Exception {
        var captor = ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender, atLeast(0)).delete(captor.capture());
        return new ArrayList<>(captor.getAllValues());
    }

    private static boolean isRemovalMessage(SendMessage message) {
        return message != null && REMOVE_TEXT.equals(message.getText());
    }

    private static boolean isSummaryMessage(SendMessage message) {
        return message != null && message.getText() != null
                && (message.getText().equals("🏁 Урок завершён!") || message.getText().equals("Сводка"));
    }

    private static Message message(int messageId) {
        var message = new Message();
        message.setMessageId(messageId);
        return message;
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }

    private static Update textUpdate() {
        var message = new Message();
        message.setMessageId(1);
        message.setChat(chat(CHAT_ID));
        message.setText("hello");

        var update = new Update();
        update.setMessage(message);
        return update;
    }

    private static org.telegram.telegrambots.meta.api.objects.Chat chat(Long chatId) {
        var chat = new org.telegram.telegrambots.meta.api.objects.Chat();
        chat.setId(chatId);
        return chat;
    }
}
