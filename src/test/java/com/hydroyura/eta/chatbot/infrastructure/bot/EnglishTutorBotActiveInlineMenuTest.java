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
import com.hydroyura.eta.chatbot.domain.action.ActionResult.TextMessage;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Конвейер {@code EnglishTutorBot}: отслеживание активного inline-меню, замена экрана,
 * редактирование на месте, fail-soft удаления/сохранения и {@code reRender} (test-plan
 * TP-20…TP-33, design D4–D7).
 */
class EnglishTutorBotActiveInlineMenuTest {

    private static final Long CHAT_ID = 777L;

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
    void shouldDeletePreviousMenuBeforeDeliveryAndPersistNewMenuId() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(10));
        givenResult(new ActionResult.TextWithInlineKeyboard("Экран", KB));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        order.verify(responseSender).send(any(SendMessage.class));

        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(10);
        verify(chatService, times(2)).save(chat);
    }

    @Test
    void shouldDeletePreviousMenuBeforeServiceReplyKeyboardRemovalMessage() throws Exception {
        chat.updateState(ChatState.ACTIVE);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(6), message(7));
        applyResultChangingStateTo(ChatState.ACCOUNT, new ActionResult.TextWithInlineKeyboard("Кабинет", KB));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        order.verify(responseSender).send(argThat((SendMessage message) -> "...".equals(message.getText())));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 6));
        order.verify(responseSender).send(argThat((SendMessage message) -> "Кабинет".equals(message.getText())));

        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(7);
    }

    @Test
    void shouldKeepActiveMenuOnInformationalResponseWithoutKeyboard() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        givenResult(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));

        bot.onUpdateReceived(textUpdate());

        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(responseSender).send(any(SendMessage.class));
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(5);
    }

    @Test
    void shouldKeepTrackingOnInPlaceEditWithKeyboard() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        givenResult(new ActionResult.EditMessageText(5, "Меню ученика", KB));

        bot.onUpdateReceived(textUpdate());

        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(responseSender).edit(any());
        verify(responseSender, never()).send(any(SendMessage.class));
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(5);
    }

    @Test
    void shouldClearTrackingOnInPlaceEditWithoutKeyboard() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        givenResult(new ActionResult.EditMessageText(5, "Введите перевод", List.of()));

        bot.onUpdateReceived(textUpdate());

        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(responseSender).edit(any());
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isNull();
    }

    @Test
    void shouldDeleteTrackedMenuAndTrackEditedMessageWhenEditTargetsAnotherMessage() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        givenResult(new ActionResult.EditMessageText(9, "Другой экран", KB));

        bot.onUpdateReceived(textUpdate());

        verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        verify(responseSender).edit(any());
        verify(responseSender, never()).send(any(SendMessage.class));
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(9);
    }

    @Test
    void shouldDeliverNewScreenAndLogWarnWhenDeleteFails() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(10));
        doThrow(new TelegramApiException("delete boom")).when(responseSender).delete(any(DeleteMessage.class));
        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender).send(argThat((SendMessage message) -> "Новый экран".equals(message.getText())));
        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("chatId=777").contains(
                    "failed to delete stale inline message")
                    .contains("5");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(sentTexts()).doesNotContain(Messages.UNEXPECTED_ERROR);
        verify(chatService, times(2)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(10);
    }

    @Test
    void shouldDeleteOnceWhenCleanupIdEqualsTrackedMenuId() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB, 5));

        bot.onUpdateReceived(textUpdate());

        var captor = ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender, times(1)).delete(captor.capture());
        assertThat(captor.getValue().getMessageId()).isEqualTo(5);
    }

    @Test
    void shouldDeleteCleanupThenTrackedWhenIdsDiffer() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB, 7));

        bot.onUpdateReceived(textUpdate());

        var captor = ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender, times(2)).delete(captor.capture());
        assertThat(captor.getAllValues()).extracting(DeleteMessage::getMessageId).containsExactly(7, 5);
    }

    @Test
    void shouldContinueDeletingSecondMessageWhenFirstDeleteFailsAndLogWarn() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        doThrow(new TelegramApiException("delete 7 boom")).when(responseSender)
                .delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 7));
        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB, 7));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender, times(2)).delete(captor.capture());
        assertThat(captor.getAllValues()).extracting(DeleteMessage::getMessageId).containsExactly(7, 5);
        verify(responseSender).send(argThat((SendMessage message) -> "Новый экран".equals(message.getText())));
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("failed to delete stale inline message").contains("7");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldLogWarnAndNotNotifyWhenSecondSaveFails() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(10));
        var saveCalls = new AtomicInteger();
        doAnswer(invocation -> {
            if (saveCalls.getAndIncrement() == 1) {
                throw new RuntimeException("db down");
            }
            return null;
        }).when(chatService).save(any());
        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender).send(argThat((SendMessage message) -> "Новый экран".equals(message.getText())));
        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("failed to persist active inline menu id");
        });
        assertThat(sentTexts()).doesNotContain(Messages.UNEXPECTED_ERROR);
        verify(chatService, times(2)).save(chat);
    }

    @Test
    void shouldDeleteSnapshotTrackedMenuEvenWhenTransitionClearsContext() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(stateMachine.applyAction(any(), any())).thenAnswer(invocation -> {
            chat.removeAll(ContextKey.TEACHER_BOUND_KEYS);
            chat.remove(ContextKey.ACTIVE_INLINE_MENU_ID);
            chat.updateState(ChatState.ACTIVE);
            return new ActionResult.TextResponse("Главное меню");
        });

        bot.onUpdateReceived(textUpdate());

        verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isNull();
    }

    @Test
    void shouldDeleteBeforeFirstDocumentAndTrackTextMessageWithKeyboardOnSendDocuments() throws Exception {
        chat.updateState(ChatState.EXERCISE_REVIEW);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(20));
        givenResult(new ActionResult.SendDocuments(
                List.of(new ActionResult.SendDocument("student.pdf", new byte[]{1}, null),
                        new ActionResult.SendDocument("teacher.pdf", new byte[]{2}, null)),
                "Упражнение готово",
                KB));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        order.verify(responseSender, times(2)).send(any(SendDocument.class));
        order.verify(responseSender).send(any(SendMessage.class));
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(20);
    }

    @Test
    void shouldDeleteBeforeFirstPartAndTrackLastTextMessageWithKeyboard() throws Exception {
        chat.updateState(ChatState.EXERCISE_REVIEW);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(11), message(12));
        givenResult(new ActionResult.TextMessages(List.of(
                new TextMessage("часть 1", List.of()),
                new TextMessage("часть 2", KB))));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == 5));
        order.verify(responseSender).send(argThat((SendMessage message) -> "часть 1".equals(message.getText())));
        order.verify(responseSender).send(argThat((SendMessage message) -> "часть 2".equals(message.getText())));
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(12);
    }

    @Test
    void shouldTrackSentMenuFromReRenderWithoutAdditionalDeletes() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(responseSender.send(any(SendMessage.class)))
                .thenThrow(new TelegramApiException("send boom"))
                .thenReturn(message(30));
        when(stateMachine.render(chat)).thenReturn(TopicSelectionView.thematicPromptFresh());
        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(stateMachine, times(1)).render(chat);
        var captor = ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender, times(1)).delete(captor.capture());
        assertThat(captor.getValue().getMessageId()).isEqualTo(5);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(30);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Telegram send failure"));
        verify(chatService, times(2)).save(chat);
    }

    @Test
    void shouldResetCorruptedActiveInlineMenuIdOnInformationalUpdate() throws Exception {
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.restoreContext(java.util.Map.of("activeInlineMenuId", "not-an-int"));
        givenResult(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender).send(any(SendMessage.class));
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isNull();
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("corrupted active inline menu id");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);

        givenResult(new ActionResult.TextWithInlineKeyboard("Новый экран", KB));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(40));
        bot.onUpdateReceived(textUpdate());

        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(40);
        assertThat(appender.list).filteredOn(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("corrupted active inline menu id")).hasSize(1);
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

    private static Message message(int messageId) {
        var message = new Message();
        message.setMessageId(messageId);
        return message;
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }

    private List<String> sentTexts() throws Exception {
        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, org.mockito.Mockito.atLeast(0)).send(captor.capture());
        var texts = new ArrayList<String>();
        captor.getAllValues().forEach(message -> texts.add(message.getText()));
        return texts;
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
